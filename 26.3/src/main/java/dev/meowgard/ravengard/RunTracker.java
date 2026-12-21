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
                try { return Integer.parseInt(m.group(1).replace(",", "")) * stack.getCount(); } catch (NumberFormatException ignored) {}
            }
        }
        return 0;
    }

    /** Your inventory's worth: hotbar, inventory, armor and offhand. */
    private static int inventoryValue(Minecraft mc) {
        var inv = mc.player.getInventory();
        int sum = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) sum += crowns(inv.getItem(i));
        return sum;
    }

    public static void onChat(String plain) {
        if (!plain.trim().equals(START)) return;
        inRun = true;
        inRunSince = System.currentTimeMillis();
        if (!Config.get().ravengard.runProfit) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        active = true;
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
    }
    private static boolean sawDungeon;

    private static boolean dead(Minecraft mc) {
        return mc.player.isDeadOrDying() || mc.gui.screen() instanceof DeathScreen
            || (mc.gameMode != null && mc.gameMode.getPlayerMode() == GameType.SPECTATOR);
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
        String time = time(System.currentTimeMillis() - startedAt);
        if (died) Chat.info("§cYou died §7(" + time + "): lost §e" + now + " Crowns §7of loot. Profit: " + signed(profit) + " §7(you brought §e" + brought + "§7)");
        else Chat.info("§aRun over §7(" + time + "): left with §e" + now + " Crowns§7. Profit: " + signed(profit) + " §7(you brought §e" + brought + "§7)");
    }

    private static List<Component> lines() {
        if (!active && runs == 0) return null;
        List<Component> l = new ArrayList<>();
        if (active) {
            l.add(Component.literal("§6§lRun Profit §7(" + time(System.currentTimeMillis() - startedAt) + ")"));
            l.add(Component.literal("§7Brought: §e" + brought));
            l.add(Component.literal("§7Now: §e" + now));
            l.add(Component.literal("§7Profit: " + signed(now - brought)));
        } else l.add(Component.literal("§6§lRun Profit"));
        if (runs > 0) l.add(Component.literal("§8Total: " + signed(total) + " §8(" + runs + (runs == 1 ? " run)" : " runs)")));
        return l;
    }

    private static String signed(int x) { return (x >= 0 ? "§a+" : "§c") + x; }

    private static String time(long ms) { long s = ms / 1000; return String.format("%02d:%02d", s / 60, s % 60); }
}
