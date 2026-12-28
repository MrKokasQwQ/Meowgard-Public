package dev.meowgard.ravengard;

import dev.meowgard.core.Chat;
import dev.meowgard.core.Config;
import dev.meowgard.core.Hud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.GameType;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Profit per run, in Crowns. Looted items have a "5 Crowns" line in their lore (starter gear has none).
 * "The game starts in 20 seconds!" starts a run: what your inventory is worth then is what you brought. While the run
 * goes, your inventory's worth is read every second (no menu needed: the game already has your inventory).
 * The run ends when you die (you lose it all: profit = minus what you brought) or leave the server (profit = what you
 * left with minus what you brought). Only reads; nothing is sent.
 */
public final class RunTracker {
    private RunTracker() {}

    private static final String START = "The game starts in 20 seconds!";
    private static final Pattern CROWNS = Pattern.compile("(\\d[\\d,]*)\\s*Crowns?\\b");

    private static boolean active;
    /** In a dungeon: from the start message until you die or leave, whether Run Profit is on or not (Loot Highlight uses it). */
    private static boolean inRun;
    private static long inRunSince;

    /** HUD says dungeon (true) / town (false), or null with no Ravengard HUD line. */
    private static Boolean hudDungeon;

    /** In a dungeon: Ravengard's HUD line decides when it's there (#FEFD08 pieces: town = clock + a place name like
     *  "Ravenport", dungeon = only a timer and numbers), else the start message until death/leave. */
    /** Clears the session total and the current run's numbers (button + /mg profit reset). */
    public static void reset() {
        active = false;
        runs = 0; total = 0; brought = 0; now = 0;
        save();
        Chat.info("Run profit reset.");
    }

    /** In Ravengard at all (its HUD line is there, town or dungeon). */
    public static boolean inRavengard() { return hudDungeon != null || inRun; }

    public static boolean inRun() { return hudDungeon != null ? hudDungeon : inRun; }

    private static Boolean readHud(Minecraft mc) {
        for (net.minecraft.world.scores.PlayerTeam team : mc.level.getScoreboard().getPlayerTeams()) {
            boolean[] seen = {false, false};  // {has #FEFD08 text, has a letter in it}
            team.getPlayerPrefix().visit((style, text) -> {
                var col = style.getColor();
                if (col != null && col.getValue() == 0xFEFD08 && !text.isBlank()) {
                    seen[0] = true;
                    if (text.chars().anyMatch(Character::isLetter)) seen[1] = true;
                }
                return java.util.Optional.empty();
            }, net.minecraft.network.chat.Style.EMPTY);
            if (seen[0]) return !seen[1];
        }
        return null;
    }
    private static long startedAt, lastStartMsg;
    private static int brought, now, tick;
    /** All runs since the last reset (kept over restarts in config/meowgard/run-profit.json). */
    private static int runs, total;

    private static java.nio.file.Path file() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("meowgard").resolve("run-profit.json");
    }

    private static void load() {
        try {
            var o = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(file())).getAsJsonObject();
            runs = o.get("runs").getAsInt(); total = o.get("total").getAsInt();
        } catch (Exception ignored) {}
    }

    private static void save() {
        try {
            java.nio.file.Files.createDirectories(file().getParent());
            java.nio.file.Files.writeString(file(), "{\"runs\": " + runs + ", \"total\": " + total + "}");
        } catch (Exception ignored) {}
    }

    public static void init() {
        load();
        Hud.addLines("run_profit", "Run Profit", 4, 160, () -> Config.get().ravengard.runProfit, RunTracker::lines, () -> List.of(
            Component.literal("§6§lRun Profit §7(03:12)"), Component.literal("§7Brought: §e40"), Component.literal("§7Now: §e95"),
            Component.literal("§7Profit: §a+55"), Component.literal("§8Total: §a+120 §8(3 runs)")));
    }

    /** Crowns an item is worth (its lore line × how many there are), 0 if it has none. */
    public static int crowns(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore == null) return 0;
        for (Component line : lore.lines()) {
            Matcher m = CROWNS.matcher(Chat.strip(line.getString()));
            if (m.find()) {
                if (crownIcon == null) crownIcon = icon(line);
                try { return Integer.parseInt(m.group(1).replace(",", "")) * stack.getCount(); } catch (NumberFormatException ignored) {}
            }
        }
        return 0;
    }

    /** Ravengard's crown symbol, copied from the first "<crown>5 Crowns" lore line we read (its own font/colour). */
    private static Component crownIcon;
    public static Component crownIcon() { return crownIcon; }
    /** The copied crown, or a gold 👑 from the game's font until an item with crowns was read (e.g. after a restart). */
    private static Component crown() {
        return crownIcon != null ? crownIcon.copy() : Component.literal("👑").withStyle(net.minecraft.ChatFormatting.GOLD);
    }

    private static Component icon(Component line) {
        Component[] out = {null};
        line.visit((style, text) -> {
            String t = text.strip();
            if (!t.isEmpty() && !Character.isDigit(t.charAt(0)) && !t.startsWith("Crown")) {
                out[0] = Component.literal(t.split("[\\d ]")[0]).withStyle(style);
                return java.util.Optional.of(Boolean.TRUE);
            }
            return java.util.Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        return out[0] == null || out[0].getString().isEmpty() ? null : out[0];
    }

    /** "<crown>n" in yellow, or "n Crowns" before we've seen the symbol. */
    private static Component amount(String label, int n, String colour) {
        var c = Component.literal(label);
        return c.append(crown()).append(Component.literal(colour + n));
    }

    /** Your inventory's worth: hotbar, inventory, armor and offhand. */
    private static int inventoryValue(Minecraft mc) {
        var inv = mc.player.getInventory();
        int sum = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) sum += crowns(inv.getItem(i));
        return sum;
    }

    private static final Pattern ESCAPED = Pattern.compile("^(\\S+) has escaped with \\D*([\\d,]+)!?$");
    private static final Pattern DEFEATED = Pattern.compile("^(\\S+) was defeated by .+$");

    private static final Pattern QUEUE = Pattern.compile("^(?:Successfully queued for|Queueing for) (Solos?|Trios?)\\b");
    /** "Solo" / "Trios" from the last queue message, or null. */
    public static String mode;

    public static void onChat(String plain) {
        String t = plain.trim();
        Minecraft m0 = Minecraft.getInstance();
        String me = m0.player == null ? null : m0.player.getGameProfile().name();
        Matcher em = ESCAPED.matcher(t), dm = DEFEATED.matcher(t);
        // "<you> has escaped with <crown>483!": the exact loot you left with (escaping turns you into a spectator
        // ghost, which used to count as a death)
        if (em.find() && em.group(1).equals(me)) {
            if (active) { try { now = Integer.parseInt(em.group(2).replace(",", "")); } catch (NumberFormatException ignored) {} end(false); }
            return;
        }
        Matcher km = Pattern.compile("^(\\S+) was defeated by (.+?)!?$").matcher(t);
        if (km.find() && active) {
            if (km.group(2).equals(me) && !km.group(1).equals(me)) kills++;
            if (km.group(1).equals(me)) killer = km.group(2);
        }
        if (dm.find() && dm.group(1).equals(me)) {
            if (m0.player != null) DungeonMap.died(m0.player.getX(), m0.player.getZ());
            if (active) end(true);
            return;
        }
        // "Successfully queued for Solo!" / "Queueing for Trios..." (his screenshot): solo or trios, for Discord
        Matcher qm = QUEUE.matcher(t);
        if (qm.find()) { mode = qm.group(1).toLowerCase(java.util.Locale.ROOT).startsWith("solo") ? "Solo" : "Trios"; return; }
        if (!t.equals(START)) return;
        DungeonMap.died(Double.NaN, 0);
        inRun = true;
        inRunSince = System.currentTimeMillis();
        if (!Config.get().ravengard.runProfit) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        active = true;
        kills = 0; killer = null;
        startedAt = lastStartMsg = System.currentTimeMillis();
        brought = now = inventoryValue(mc);
        sawDungeon = false;
        Chat.info("Run started: you brought §e" + brought + " Crowns §7of loot.");
    }

    public static void tick(Minecraft mc) {
        if (++tick % 20 != 0 || mc.player == null) return;
        hudDungeon = mc.level == null ? null : readHud(mc);
        if (inRun && dead(mc)) inRun = false;
        if (!active) return;
        if (dead(mc)) { end(true); return; }
        // back in town (HUD shows a place name): the run is over with what you had in the dungeon; selling in town
        // used to drop "now" and give a negative profit when Hypixel moved you without a join/leave event
        if (Boolean.FALSE.equals(hudDungeon)) { if (sawDungeon) end(false); return; }
        if (Boolean.TRUE.equals(hudDungeon)) sawDungeon = true;
        // escaping through a portal empties your inventory (you turn into a ghost) before the HUD turns to town:
        // a sudden drop to 0 keeps what you had (Kokito's clip: Now 118, then "left with 0")
        int v = inventoryValue(mc);
        if (v > 0 || now == 0) now = v;
        var items = new ArrayList<ItemStack>();
        for (int i = 0; i < mc.player.getInventory().getContainerSize(); i++) items.add(mc.player.getInventory().getItem(i));
        ItemValues.learn(items);
        Salvage.learnNames(items);
    }
    private static boolean sawDungeon;

    private static boolean dead(Minecraft mc) {
        // not spectator mode: escaping turns you into a spectator ghost too (deaths come from the chat message)
        return mc.player.isDeadOrDying() || mc.gui.screen() instanceof DeathScreen;
    }

    /** You joined another server or left: the run is over (a moment after the start is still the same run). */
    public static void onLeave() {
        if (inRun && System.currentTimeMillis() - inRunSince > 30_000) inRun = false;
        if (active && System.currentTimeMillis() - lastStartMsg > 30_000) end(false);
    }

    private static void end(boolean died) {
        active = false;
        int profit = died ? -brought : now - brought;
        runs++;
        total += profit;
        save();
        summary(died, profit);
    }

    /** Kills this run (chat "<someone> was defeated by <you>!") and who got you. */
    private static int kills;
    private static String killer;

    /** Match summary in chat when a run ends: our own layout, only on your screen. */
    private static void summary(boolean died, int profit) {
        if (!Config.get().ravengard.matchSummary) { kills = 0; killer = null; return; }
        String map = DungeonMap.loaded();
        String where = (mode != null ? mode : "") + (map != null ? (mode != null ? " · " : "") + Character.toUpperCase(map.charAt(0)) + map.substring(1) : "");
        Chat.reply(Component.literal("§8§m                                        "));
        Chat.reply(Component.literal(" ").append(crown()).append(Component.literal(" §6§lRUN SUMMARY" + (where.isEmpty() ? "" : " §8(" + where + ")"))));
        Chat.reply(Component.literal(died ? "  §7Result: §cDefeated" + (killer != null ? " §7by §f" + killer : "") : "  §7Result: §aEscaped"));
        Chat.reply(Component.literal("  §7Time: §f" + time(System.currentTimeMillis() - startedAt) + "   §7Kills: §f" + kills));
        Chat.reply(Component.literal("  §7Loot: ").append(crown()).append(Component.literal("§e" + brought + " §7→ ")).append(crown())
            .append(Component.literal("§e" + (died ? 0 : now) + "   §7Profit: " + signed(profit))));
        Chat.reply(Component.literal("§8§m                                        "));
        kills = 0; killer = null;
    }

    private static net.minecraft.network.chat.MutableComponent title() {
        var t = Component.literal("");
        t.append(crown()).append(Component.literal(" "));
        return t.append(Component.literal("§6§lRun Profit"));
    }

    private static List<Component> lines() {
        if (!active && runs == 0) return null;
        List<Component> l = new ArrayList<>();
        if (active) {
            l.add(title().append(Component.literal(" §7(" + time(System.currentTimeMillis() - startedAt) + ")")));
            l.add(amount("§7Brought: ", brought, "§e"));
            l.add(amount("§7Now: ", now, "§e"));
            l.add(Component.literal("§7Profit: ").append(crown()).append(Component.literal(signed(now - brought))));
        } else l.add(title());
        if (runs > 0) l.add(Component.literal("§8Total: ").append(crown()).append(Component.literal(signed(total) + " §8(" + runs + (runs == 1 ? " run)" : " runs)"))));
        return l;
    }

    private static String signed(int x) { return (x >= 0 ? "§a+" : "§c") + x; }

    private static String time(long ms) { long s = ms / 1000; return String.format("%02d:%02d", s / 60, s % 60); }
}
