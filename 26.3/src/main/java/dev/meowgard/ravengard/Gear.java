package dev.meowgard.ravengard;

import dev.meowgard.core.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Gear stats from the lore: weapon DPS line in the tooltip, and the upgrade compare (badge on the slot + "vs worn" lines).
 * How Ravengard writes stats (type glyph near the top, "(icon)55.62 Damage (+1.03x)" lines) and where gear is worn
 * (weapon = hotbar 1, armor 36-39, shield offhand, accessories 9-12) is from mooncake39's Ravenguard (MIT, ItemStats).
 */
public final class Gear {
    private Gear() {}

    public enum Kind { WEAPON, SHIELD, HELMET, CHESTPLATE, LEGGINGS, BOOTS, NECKLACE, EARRING, BELT, RING }
    private static final Map<Integer, Kind> KINDS = new HashMap<>();
    static {
        KINDS.put(0xE20F, Kind.HELMET); KINDS.put(0xE202, Kind.CHESTPLATE); KINDS.put(0xE212, Kind.LEGGINGS); KINDS.put(0xE209, Kind.BOOTS);
        KINDS.put(0xE219, Kind.SHIELD); KINDS.put(0xE216, Kind.NECKLACE); KINDS.put(0xE22B, Kind.EARRING); KINDS.put(0xE22C, Kind.BELT); KINDS.put(0xE22D, Kind.RING);
        for (int w : new int[]{0xE201, 0xE206, 0xE207, 0xE20B, 0xE20C, 0xE20D, 0xE20E, 0xE213, 0xE21A, 0xE222, 0xF232, 0xF233, 0xF234, 0xF235, 0xF236, 0xF237})
            KINDS.put(w, Kind.WEAPON);
    }
    private static final Pattern STAT = Pattern.compile("[\\uE000-\\uF8FF]([+-]?[\\d,]+(?:\\.\\d+)?)(%?) ([A-Za-z ]+?)(?: \\(.*)?");
    private static final Pattern SHIELD = Pattern.compile("Mitigates (\\d+(?:\\.\\d+)?)% .*");

    public record Stats(Kind kind, int glyph, Map<String, Double> stats) {}

    public static Stats of(ItemStack st) {
        ItemLore lore = st.isEmpty() ? null : st.get(DataComponents.LORE);
        if (lore == null) return null;
        Kind kind = null; int glyph = 0;
        Map<String, Double> stats = new LinkedHashMap<>();
        for (Component c : lore.lines()) {
            String line = c.getString().replaceAll("§.", "").strip();
            if (line.equals("Blueprint")) return null;
            if (kind == null) {
                int gl = line.codePoints().filter(KINDS::containsKey).findFirst().orElse(0);
                if (gl != 0) { kind = KINDS.get(gl); glyph = gl; }
            }
            Matcher m = STAT.matcher(line), s = SHIELD.matcher(line);
            if (m.matches()) stats.put(m.group(3) + m.group(2), Double.parseDouble(m.group(1).replace(",", "")));
            else if (s.matches()) stats.put("Mitigation%", Double.parseDouble(s.group(1)));
        }
        return kind == null || stats.isEmpty() ? null : new Stats(kind, glyph, stats);
    }

    /** Damage x attacks per second at full charge (a bow takes about a second to draw). 0 if not a weapon. */
    public static double dps(Stats s) {
        if (s == null || s.kind() != Kind.WEAPON) return 0;
        var m = s.stats();
        if (m.containsKey("Ranged Attack Damage")) return m.get("Ranged Attack Damage") * m.getOrDefault("Ranged Attack Speed", 1.0);
        return m.getOrDefault("Damage", 0.0) * m.getOrDefault("Attack Speed", 0.0);
    }

    /** Weapons: the same weapon type (bow vs bow, not bow vs sword) in your hotbar, not this item itself. */
    private static int slotFor(Stats c, ItemStack st, Inventory inv) {
        if (c.kind() == Kind.WEAPON) {
            for (int i = 0; i < 9; i++) { ItemStack o = inv.getItem(i); if (o == st) return -1; Stats s = of(o); if (s != null && s.glyph() == c.glyph()) return i; }
            return -1;
        }
        return slotFor(c.kind(), inv);
    }

    private static int slotFor(Kind k, Inventory inv) {
        return switch (k) {
            case WEAPON -> -1; case BOOTS -> 36; case LEGGINGS -> 37; case CHESTPLATE -> 38; case HELMET -> 39;
            case SHIELD -> Inventory.SLOT_OFFHAND;
            case NECKLACE, EARRING, BELT, RING -> {
                for (int i = 9; i <= 12; i++) { Stats o = of(inv.getItem(i)); if (o != null && o.kind() == k) yield i; }
                yield -1;
            }
        };
    }

    /** null = not an upgrade (or it IS the worn one); true = every stat as good or better; false = a trade-off. */
    public static Boolean upgrade(ItemStack st) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !Config.get().ravengard.upgrades || ClassCheck.cannotUse(st)) return null;
        Stats c = of(st);
        if (c == null) return null;
        int slot = slotFor(c, st, mc.player.getInventory());
        if (slot < 0) return null;
        ItemStack worn = mc.player.getInventory().getItem(slot);
        if (worn == st) return null;
        Stats w = of(worn);
        Map<String, Double> old = w == null ? Map.of() : w.stats();
        boolean better = false, worse = false;
        for (var e : c.stats().entrySet()) { double o = old.getOrDefault(e.getKey(), 0.0); if (e.getValue() > o + 1e-6) better = true; else if (e.getValue() < o - 1e-6) worse = true; }
        for (var e : old.entrySet()) if (!c.stats().containsKey(e.getKey()) && e.getValue() > 0) worse = true;
        return better ? !worse : null;
    }

    /** Slot badge: a little Ravengard-style diamond in the top-left corner (green = clear upgrade, gold = trade-off). */
    public static void slot(GuiGraphicsExtractor g, ItemStack st, int x, int y) {
        Boolean up = upgrade(st);
        if (up == null) return;
        int col = up ? RgStyle.GREEN : RgStyle.GOLD;
        g.pose().pushMatrix();
        g.pose().translate(x + 3.5f, y + 3.5f);
        g.pose().rotate((float) Math.toRadians(45));
        g.fill(-3, -3, 3, 3, 0xFF101010);
        g.fill(-2, -2, 2, 2, col);
        g.pose().popMatrix();
    }

    /** "(icon)36.0 DPS" in the same icon, colours and fonts as the weapon's own Damage line. */
    private static Component dpsLine(Component like, String num) {
        if (like == null) return Component.literal(num + " DPS").withColor(RgStyle.GOLD);
        List<net.minecraft.network.chat.Style> icon = new ArrayList<>(), digit = new ArrayList<>(), word = new ArrayList<>();
        List<String> iconText = new ArrayList<>();
        like.visit((style, text) -> {
            for (int cp : text.codePoints().toArray()) {
                if (cp >= 0xE000 && cp <= 0xF8FF && icon.isEmpty()) { icon.add(style); iconText.add(new String(Character.toChars(cp))); }
                else if (Character.isDigit(cp) && digit.isEmpty()) digit.add(style);
                else if (Character.isLetter(cp) && word.isEmpty()) word.add(style);
            }
            return java.util.Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        MutableComponent out = Component.empty();
        if (!icon.isEmpty()) out.append(Component.literal(iconText.get(0)).setStyle(icon.get(0)));
        out.append(Component.literal(num).setStyle(digit.isEmpty() ? net.minecraft.network.chat.Style.EMPTY.withColor(RgStyle.GOLD) : digit.get(0)));
        out.append(Component.literal(" DPS").setStyle(word.isEmpty() ? net.minecraft.network.chat.Style.EMPTY : word.get(0)));
        return out;
    }

    /** Tooltip: DPS under the weapon stats, then "Compared to what you wear" with green/red differences. */
    public static List<Component> tooltip(ItemStack st, List<Component> lines) {
        Stats s = of(st);
        if (s == null) return lines;
        List<Component> out = new ArrayList<>(lines);
        double dps = Config.get().ravengard.weaponDps ? dps(s) : 0;
        if (dps > 0) {
            int at = out.size(); Component dmg = null;
            for (int i = out.size() - 1; i > 0; i--) {
                String t = out.get(i).getString().replaceAll("§.", "").strip();
                if (!STAT.matcher(t).matches()) continue;
                if (at == out.size()) at = i + 1;
                if (dmg == null && t.contains("Damage")) dmg = out.get(i);
            }
            out.add(at, dpsLine(dmg, String.format(java.util.Locale.ROOT, "%.1f", dps)));
        }
        Minecraft mc = Minecraft.getInstance();
        if (Config.get().ravengard.upgrades && mc.player != null && upgrade(st) != null) {
            int slot = slotFor(s, st, mc.player.getInventory());
            Stats w = of(mc.player.getInventory().getItem(slot));
            Map<String, Double> old = w == null ? Map.of() : w.stats();
            out.add(Component.empty());
            out.add(Component.literal("Compared to what you wear:").withColor(RgStyle.MUTED));
            java.util.Set<String> keys = new java.util.LinkedHashSet<>(s.stats().keySet()); keys.addAll(old.keySet());
            for (String k : keys) {
                double d = s.stats().getOrDefault(k, 0.0) - old.getOrDefault(k, 0.0);
                if (Math.abs(d) < 0.005) continue;
                String name = k.endsWith("%") ? k.substring(0, k.length() - 1) : k;
                MutableComponent l = Component.literal((d > 0 ? " ▲ +" : " ▼ ") + String.format(java.util.Locale.ROOT, "%.2f", d).replaceAll("\\.?0+$", "") + (k.endsWith("%") ? "% " : " ") + name);
                out.add(l.withColor(d > 0 ? RgStyle.GREEN : RgStyle.RED));
            }
        }
        return out;
    }
}
