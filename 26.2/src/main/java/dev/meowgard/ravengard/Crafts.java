package dev.meowgard.ravengard;

import dev.meowgard.core.Chat;
import dev.meowgard.core.Config;
import dev.meowgard.core.Hud;
import dev.meowgard.core.Keys;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Crafts you're working toward (Kokito's idea): in the Crafting menu, hover a blueprint and press the craft key to
 * track it (again to stop). Its "Cost:" lines (Name (have/need)) become a HUD list with Ravengard's ✗ or our
 * matching check, the materials get an outline in menus and are protected from selling until you have enough (the
 * protect key unprotects one). Read only, nothing sent.
 */
public final class Crafts {
    private Crafts() {}
    private static final Pattern MAT = Pattern.compile("^\\s*(.+?)\\s*\\((\\d+)/(\\d+)\\)");
    /** Our check mark (assets/meowgard/font/icons.json), drawn to match Ravengard's rough ✗. */
    public static final Component CHECK = Component.literal("\ue000").withStyle(Style.EMPTY.withFont(
        new FontDescription.Resource(Identifier.fromNamespaceAndPath("meowgard", "icons"))).withColor(0xFFFFFF));
    /** Ravengard's ✗, copied from a "(0/2) ✗" lore line. */
    private static Component cross;
    public static Component cross() { return cross; }

    public static void init() {
        Hud.addLines("rg_crafts", "Crafting", 4, 240, () -> RunTracker.inRun() || !Config.get().ravengard.crafts.isEmpty(), Crafts::lines,
            () -> List.of(Component.literal("⚗ ").withStyle(st -> st.withFont(FontDescription.DEFAULT).withColor(0xC890FF)).append(Component.literal("§f§lHealth Potion")), mat("Golden Leaf Root", 0, 2), mat("Empty Vial", 1, 1)));
    }

    private static List<Component> lines() {
        var list = Config.get().ravengard.crafts;
        if (list.isEmpty()) return null;
        List<Component> l = new ArrayList<>();
        for (Config.Craft c : list) {
            l.add(Component.literal("⚗ ").withStyle(st -> st.withFont(FontDescription.DEFAULT).withColor(0xC890FF)).append(Component.literal("§f§l" + c.name)));
            for (Config.Mat m : c.mats) l.add(mat(m.name, have(m.name), m.need));
        }
        return l;
    }

    private static Component mat(String name, int have, int need) {
        MutableComponent c = Component.literal("§7 " + name + " " + (have >= need ? "§a" : "§c") + have + "/" + need + " ");
        if (have >= need) c.append(CHECK.copy());
        else if (cross != null) c.append(cross.copy());
        else c.append(Component.literal("§c✗"));
        return c;
    }

    /** How many of an item (by name) you carry. */
    public static int have(String name) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return 0;
        int n = 0;
        var inv = mc.player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (!st.isEmpty() && Chat.strip(st.getHoverName().getString()).equals(name)) n += st.getCount();
        }
        // + what sits in Ravengard's Materials bag (read when you open it, or from a blueprint's "(n/m)" lines)
        return n + Config.get().ravengard.matBag.getOrDefault(name, 0);
    }

    private static int carried(String name) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return 0;
        int n = 0;
        var inv = mc.player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (!st.isEmpty() && Chat.strip(st.getHoverName().getString()).equals(name)) n += st.getCount();
        }
        return n;
    }

    /** A material of a tracked craft you still need more of (outline + protected). */
    public static boolean needed(ItemStack st) {
        if (st == null || st.isEmpty()) return false;
        var list = Config.get().ravengard.crafts;
        if (list.isEmpty()) return false;
        String name = Chat.strip(st.getHoverName().getString());
        for (Config.Craft c : list) for (Config.Mat m : c.mats) if (m.name.equals(name)) return true;
        return false;
    }

    /** A material whose count is still short (for loot/chest outlines). */
    public static boolean stillShort(String name) {
        for (Config.Craft c : Config.get().ravengard.crafts) for (Config.Mat m : c.mats) if (m.name.equals(name) && have(name) < m.need) return true;
        return false;
    }

    /** Menu buttons in the Materials menu ("Next Page", "Go Back", ...): their names start with Ravengard icon glyphs. */
    public static boolean button(String name) {
        for (char c : name.toCharArray()) if (c >= 0xE000 && c <= 0xF8FF || Character.isSurrogate(c)) return true;
        return java.util.Set.of("Go Back", "Next Page", "Previous Page", "Lock Box", "Close").contains(name.trim()) || name.contains("Material Stor");
    }

    public static void tick(Minecraft mc) {
        // the Materials menu (his screenshot): its own slots are the bag; remember the counts
        if (mc.gui.screen() instanceof AbstractContainerScreen<?> ms && ms.getTitle().getString().contains("Materials") && mc.player != null) {
            java.util.Map<String, Integer> bag = new java.util.HashMap<>();
            java.util.List<ItemStack> dump = new java.util.ArrayList<>();
            for (var sl : ms.getMenu().slots) {
                if (sl.container == mc.player.getInventory() || !sl.hasItem()) continue;
                ItemStack st = sl.getItem();
                if (st.get(DataComponents.LORE) == null || Chat.strip(st.getHoverName().getString()).contains("Expand") || button(Chat.strip(st.getHoverName().getString()))) continue;
                bag.merge(Chat.strip(st.getHoverName().getString()).trim(), st.getCount(), Integer::sum);
                Salvage.picture(st);
                dump.add(st);
            }
            var cur = Config.get().ravengard.matBag;
            if (!bag.equals(cur)) { cur.clear(); cur.putAll(bag); Config.save(); Salvage.dumpMenu(dump); }
        }
        int key = Config.get().ravengard.craftKey;
        if (key < 0 || Keys.pressedMods(key) < 0) return;
        if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> s)) return;
        var slot = ((dev.meowgard.mixin.ContainerScreenAccessor) s).meowgard$hoveredSlot();
        if (slot == null || !slot.hasItem()) return;
        toggle(slot.getItem());
    }

    private static void toggle(ItemStack st) {
        ItemLore lore = st.get(DataComponents.LORE);
        if (lore == null) return;
        String name = Chat.strip(st.getHoverName().getString()).trim();
        var list = Config.get().ravengard.crafts;
        if (list.removeIf(c -> c.name.equals(name))) { Chat.info("§7No longer tracking §f" + name); Config.save(); return; }
        Config.Craft c = new Config.Craft();
        c.name = name;
        boolean cost = false;
        for (Component line : lore.lines()) {
            String t = Chat.strip(line.getString());
            if (t.trim().startsWith("Cost")) { cost = true; continue; }
            if (!cost) continue;
            Matcher m = MAT.matcher(t);
            if (!m.find()) continue;
            Config.Mat mat = new Config.Mat();
            mat.name = m.group(1).trim(); mat.need = Integer.parseInt(m.group(3));
            c.mats.add(mat);
            if (cross == null) cross = crossOf(line);
        }
        if (c.mats.isEmpty()) { Chat.info("§c" + name + " has no Cost: lines (hover a blueprint in the Crafting menu)"); return; }
        list.add(c);
        Config.save();
        Chat.info("§aTracking §f" + name + " §7(" + c.mats.size() + " materials). Press the key on it again to stop.");
    }

    /** The piece after "(a/b)" in a lore line: Ravengard's ✗ in its own font/colour. */
    private static Component crossOf(Component line) {
        Component[] out = {null};
        boolean[] after = {false};
        line.visit((style, text) -> {
            if (after[0] && !text.isBlank()) { out[0] = Component.literal(text.strip()).withStyle(style); return java.util.Optional.of(Boolean.TRUE); }
            if (text.contains(")")) {
                String rest = text.substring(text.lastIndexOf(')') + 1).strip();
                if (!rest.isEmpty()) { out[0] = Component.literal(rest).withStyle(style); return java.util.Optional.of(Boolean.TRUE); }
                after[0] = true;
            }
            return java.util.Optional.empty();
        }, Style.EMPTY);
        return out[0];
    }

    /** Tooltip lines like "Medical Tonic (1/1)" with no ✗ get our check. */
    public static List<Component> checks(List<Component> lines) {
        List<Component> out = new ArrayList<>(lines.size());
        for (Component c : lines) {
            String t = c.getString();
            Matcher m = MAT.matcher(Chat.strip(t));
            boolean found = m.find();
            if (found) {   // Hypixel's own count (it includes the Materials bag): the bag holds whatever you don't carry
                String n = m.group(1).trim();
                int bag = Math.max(0, Integer.parseInt(m.group(2)) - carried(n));
                var cur = Config.get().ravengard.matBag;
                if (bag < 50 && !Integer.valueOf(bag).equals(cur.getOrDefault(n, 0))) { cur.put(n, bag); Config.save(); }
            }
            if (found && Integer.parseInt(m.group(2)) >= Integer.parseInt(m.group(3)) && t.strip().endsWith(")"))
                out.add(c.copy().append(Component.literal(" ")).append(CHECK.copy()));
            else out.add(c);
        }
        return out;
    }
}
