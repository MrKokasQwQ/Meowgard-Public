package dev.meowgard.ravengard;

import dev.meowgard.core.Chat;

import dev.meowgard.core.Config;
import dev.meowgard.core.Hud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ability HUD: your two abilities (R and F) with their icons. Blue while the ability is active, grey while it cools down.
 * The ability items are found in your inventory by their "Press R to use!" line; "Cooldown: 25s" and
 * "over 10 seconds" / "for 10 seconds" come from the same lore ("next attack" abilities stay blue until you attack).
 * An earring's "+9% Ability Cooldown Reduction" shortens the cooldown. Use =
 * (the chat line "You used your War Cry ability!"; nothing is sent); a cooldown the server puts on the item wins over the guess.
 */
public final class AbilityHud {
    private AbilityHud() {}

    private static final Pattern PRESS = Pattern.compile("Press (\\S+) to use");
    private static final Pattern COOLDOWN = Pattern.compile("Cooldown:\\s*(\\d+(?:\\.\\d+)?)\\s*s");
    private static final Pattern DURATION = Pattern.compile("(?:over|for)\\s+(?:the\\s+next\\s+)?(\\d+(?:\\.\\d+)?)\\s+seconds?");
    private static final Pattern REDUCTION = Pattern.compile("\\+(\\d+(?:\\.\\d+)?)%\\s*Ability Cooldown Reduction");

    private static final class Slot {
        final String label;
        ItemStack stack = ItemStack.EMPTY;
        double cooldown, duration;
        boolean nextAttack, wasDown;
        long activeEnd, cdStart, cdEnd;
        Slot(String label) { this.label = label; }
    }

    private static final Slot R = new Slot("R"), F = new Slot("F");
    private static double reduction;
    private static boolean attackWasDown;
    private static int tick;

    static boolean on() { return Config.get().ravengard.abilityHud && (RunTracker.inRun() || Hud.editing); }

    public static void init() {
        Hud.add("rg_abilities", "Abilities", 4, 220, AbilityHud::on, AbilityHud::draw);
    }

    public static void tick(Minecraft mc) {
        if (mc.player == null || !on()) return;
        if (tick++ % 20 == 0) scan(mc);
        long now = System.currentTimeMillis();
        boolean free = mc.gui.screen() == null;
        boolean atk = mc.options.keyAttack.isDown();
        if (atk && !attackWasDown && free) for (Slot s : new Slot[]{R, F})
            if (s.nextAttack && s.activeEnd > now && now - s.cdStart > 150) s.activeEnd = now;
        attackWasDown = atk;
        // the server's own cooldown on the item, if it sends one
        for (Slot s : new Slot[]{R, F}) {
            if (s.stack.isEmpty()) continue;
            float p = mc.player.getCooldowns().getCooldownPercent(s.stack, 0);
            if (p > 0 && s.cdEnd < now) use(s, now);
        }
    }

    private static final Pattern USED = Pattern.compile("You used your (.+?) ability!");

    /** "You used your War Cry ability!" starts the timer of the ability with that name. */
    public static void onChat(String plain) {
        if (!Config.get().ravengard.abilityHud) return;
        Matcher m = USED.matcher(plain);
        if (!m.find()) return;
        String name = m.group(1).trim();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && tick > 0) scan(mc);
        for (Slot s : new Slot[]{R, F})
            if (!s.stack.isEmpty() && s.stack.getHoverName().getString().contains(name)) { use(s, System.currentTimeMillis()); return; }
    }

    private static void use(Slot s, long now) {
        // his /mg abilities with a 2% earring: the lore itself already says the shorter time (25s -> 24s, 50s -> 49s),
        // so the reduction isn't applied again
        long cd = (long) (s.cooldown * 1000);
        s.cdStart = now;
        s.cdEnd = now + cd;
        s.activeEnd = s.duration > 0 ? now + (long) (s.duration * 1000) : s.nextAttack ? s.cdEnd : now;
    }

    private static void scan(Minecraft mc) {
        var inv = mc.player.getInventory();
        String rKey = mc.options.keyDrop.getTranslatedKeyMessage().getString();
        String fKey = mc.options.keySwapOffhand.getTranslatedKeyMessage().getString();
        ItemStack r = ItemStack.EMPTY, f = ItemStack.EMPTY;
        double red = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            ItemLore lore = st.get(DataComponents.LORE);
            if (lore == null) continue;
            String text = String.join("\n", lore.lines().stream().map(Component::getString).toList());
            Matcher m = REDUCTION.matcher(text);
            // Kokito: an earring's reduction counts only in the earring slot (accessory row = inventory 9-12), any other
            // item's (mage weapons) only while you hold it
            boolean earring = text.contains("EARRING") || Chat.strip(st.getHoverName().getString()).contains("Earring");
            boolean counts = earring ? i >= 9 && i <= 12 : i == inv.getSelectedSlot();
            if (counts && m.find()) red = Math.max(red, Double.parseDouble(m.group(1)));
            // his tooltips: "Ability: Charge" ... "Cooldown: 25s" ... "Press R to use!" (the key name is whatever the
            // lore says; not always your own key name, so any "Press X to use" counts)
            Matcher pk = PRESS.matcher(text);
            if (!pk.find()) continue;
            String key = pk.group(1);
            if (key.equalsIgnoreCase(rKey) || key.equalsIgnoreCase("R")) { if (r.isEmpty()) r = st; }
            else if (key.equalsIgnoreCase(fKey) || key.equalsIgnoreCase("F")) { if (f.isEmpty()) f = st; }
            else if (r.isEmpty()) r = st; else if (f.isEmpty()) f = st;
        }
        // the two ability icons may sit in menu slots outside the normal inventory (next to the armor)
        if (r.isEmpty() || f.isEmpty()) for (var sl : mc.player.inventoryMenu.slots) {
            ItemStack st = sl.getItem();
            if (st == r || st == f) continue;
            ItemLore lore = st.get(DataComponents.LORE);
            if (lore == null) continue;
            Matcher pk = PRESS.matcher(String.join("\n", lore.lines().stream().map(Component::getString).toList()));
            if (!pk.find()) continue;
            String key = pk.group(1);
            if (r.isEmpty() && !key.equalsIgnoreCase(fKey) && !key.equalsIgnoreCase("F")) r = st;
            else if (f.isEmpty()) f = st;
        }
        reduction = red;
        set(R, r);
        set(F, f);
    }

    /** /mg abilities: what the timers found (to check in game). */
    public static String report() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) scan(mc);
        StringBuilder b = new StringBuilder();
        for (Slot s : new Slot[]{R, F})
            b.append(s.label).append(": ").append(s.stack.isEmpty() ? "nothing found" : Chat.strip(s.stack.getHoverName().getString())
                + " (cooldown " + s.cooldown + "s, active " + (s.nextAttack ? "until next attack" : s.duration + "s") + ")").append("\n");
        return b.append("Cooldown reduction: ").append(reduction).append("%, in a run: ").append(RunTracker.inRun()).toString();
    }

    private static void set(Slot s, ItemStack st) {
        s.stack = st;
        if (st.isEmpty()) return;
        String text = String.join("\n", st.get(DataComponents.LORE).lines().stream().map(Component::getString).toList());
        Matcher m = COOLDOWN.matcher(text);
        s.cooldown = m.find() ? Double.parseDouble(m.group(1)) : 0;
        m = DURATION.matcher(text);
        s.duration = m.find() ? Double.parseDouble(m.group(1)) : 0;
        s.nextAttack = text.toLowerCase(Locale.ROOT).contains("next attack");
    }

    private static int[] draw(GuiGraphicsExtractor g, boolean preview) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        int x = 0;
        for (Slot s : new Slot[]{R, F}) {
            ItemStack icon = s.stack;
            long activeLeft = s.activeEnd - now, cdLeft = s.cdEnd - now, cdLen = Math.max(1, s.cdEnd - s.cdStart);
            if (preview && icon.isEmpty()) {
                icon = new ItemStack(s == R ? Items.IRON_AXE : Items.GOLDEN_APPLE);
                activeLeft = s == R ? 6000 : 0; cdLeft = s == R ? 20000 : 12000; cdLen = 25000;
            }
            if (icon.isEmpty()) continue;
            g.fill(x, 0, x + 22, 22, 0xAA1A1A24);
            g.item(icon, x + 3, 3);
            String timer = null;
            if (activeLeft > 0) {
                long len = Math.max(1, s.duration > 0 ? (long) (s.duration * 1000) : cdLen);
                int h = (int) Math.ceil(22 * Math.min(1, activeLeft / (double) len));
                g.fill(x, 22 - h, x + 22, 22, 0x883C8CFF);
                timer = secs(activeLeft);
            } else if (cdLeft > 0) {
                int h = (int) Math.ceil(22 * Math.min(1, cdLeft / (double) cdLen));
                g.fill(x, 22 - h, x + 22, 22, 0xAA505050);
                timer = secs(cdLeft);
            }
            if (timer != null) g.text(mc.font, timer, x + 11 - mc.font.width(timer) / 2, 7, activeLeft > 0 ? 0xFF9FD4FF : 0xFFFFFFFF, true);
            g.text(mc.font, s.label, x + 11 - mc.font.width(s.label) / 2, 24, 0xFFFFFFFF, true);
            x += 26;
        }
        return new int[]{Math.max(22, x - 4), 33};
    }

    private static String secs(long ms) {
        return ms >= 10000 ? (ms / 1000) + "" : String.format(Locale.ROOT, "%.1f", ms / 1000.0);
    }
}
