package dev.meowgard.ravengard;

import dev.meowgard.core.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Locale;

/** Red ✗ on items for another class (Hypixel misses some in the Crafting menu). Item class = a lore line that is just a
 *  class name (the "KNIGHT" tag); your class = the tag on your R/F ability items ("Press X to use"), remembered. */
public final class ClassCheck {
    private ClassCheck() {}
    private static final List<String> CLASSES = List.of("KNIGHT", "WARRIOR", "HUNTER", "ROGUE", "SORCERER", "SHAMAN", "ASSASSIN", "MAGE", "RANGER", "ARCHER", "PALADIN", "CLERIC", "PRIEST", "BERSERKER", "DRUID", "NECROMANCER");
    private static long lastScan;

    /** The class tag in an item's lore, or null. */
    static String classOf(ItemStack s) {
        var lore = s.get(DataComponents.LORE);
        if (lore == null) return null;
        for (Component line : lore.lines()) {
            StringBuilder b = new StringBuilder();
            for (char c : line.getString().toCharArray()) if (c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z') b.append(c);
            String w = b.toString().toUpperCase(Locale.ROOT);
            if (CLASSES.contains(w)) return w;
        }
        return null;
    }

    /** Hypixel's own lore warning (his screenshot): "Your class cannot use this item!". */
    private static boolean warned(ItemStack s) {
        var lore = s.get(DataComponents.LORE);
        if (lore == null) return false;
        for (Component line : lore.lines()) if (line.getString().contains("class cannot use")) return true;
        return false;
    }

    private static boolean ability(ItemStack s) {
        var lore = s.get(DataComponents.LORE);
        if (lore == null) return false;
        for (Component line : lore.lines()) if (line.getString().matches("(?i).*press .+ to use.*")) return true;
        return false;
    }

    private static String mine() {
        var rg = Config.get().ravengard;
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        if (mc.player != null && now - lastScan > 1000) {
            lastScan = now;
            for (ItemStack s : mc.player.getInventory().getNonEquipmentItems()) {
                if (s.isEmpty() || !ability(s)) continue;
                String c = classOf(s);
                if (c != null && !c.equals(rg.myClass)) { rg.myClass = c; Config.save(); }
                if (c != null) break;
            }
        }
        return rg.myClass == null || rg.myClass.isEmpty() ? null : rg.myClass;
    }

    public static boolean cannotUse(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (warned(stack)) return true;
        String c = classOf(stack), me = c == null ? null : mine();
        return me != null && !me.equals(c);
    }

    public static void slot(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
        if (!cannotUse(stack)) return;
        Component x2 = Crafts.cross() != null ? Crafts.cross().copy() : Component.literal("§c✗");
        var font = Minecraft.getInstance().font;
        g.text(font, x2, x + 17 - font.width(x2), y + 9, 0xFFFFFFFF, true);
    }
}
