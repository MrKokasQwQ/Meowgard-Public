package dev.meowgard.ravengard;

import dev.meowgard.core.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import dev.meowgard.core.Chat;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** In menus: each item's crown value small at the top of its slot, and an outline on valuable ones (worth
 *  valuableMin crowns or more, his own number). Only drawing, nothing sent. */
public final class ItemValues {
    private ItemValues() {}

    // ------------------------------------------------------------------ loot in the world
    /** Crowns per item model, learned from items you carry (the dungeon's loot displays use the same model, read
     *  only). Saved in config/meowgard/item-values.json so it grows over runs. */
    private static final java.util.Map<String, Integer> LEARNED = new java.util.HashMap<>();
    private static boolean loaded, dirty;

    private static java.nio.file.Path file() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("meowgard").resolve("item-values.json");
    }

    private static void load() {
        if (loaded) return;
        loaded = true;
        try {
            var o = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(file())).getAsJsonObject();
            for (var e : o.entrySet()) LEARNED.put(e.getKey(), e.getValue().getAsInt());
        } catch (Exception ignored) {}
    }

    /** Called every second in a run with your inventory: remembers model -> crowns for one item. */
    public static void learn(Iterable<ItemStack> items) {
        load();
        for (ItemStack st : items) {
            if (st.isEmpty()) continue;
            var id = st.get(net.minecraft.core.component.DataComponents.ITEM_MODEL);
            int v = RunTracker.crowns(st);
            if (id == null || v <= 0) continue;
            int each = v / Math.max(1, st.getCount());
            Integer old = LEARNED.get(id.toString());
            if (old == null || each < old) { LEARNED.put(id.toString(), each); dirty = true; }   // base value: the lowest seen
        }
        if (!dirty) return;
        dirty = false;
        try {
            var o = new com.google.gson.JsonObject();
            LEARNED.forEach(o::addProperty);
            java.nio.file.Files.createDirectories(file().getParent());
            java.nio.file.Files.writeString(file(), o.toString());
        } catch (Exception ignored) {}
    }

    /** A loot display showing a material you still need (only if Hypixel sends the item's name with it). */
    public static boolean craftMaterial(net.minecraft.world.entity.Entity e) {
        var vals = e.getEntityData().getNonDefaultValues();
        if (vals != null) for (var v : vals)
            if (v.value() instanceof ItemStack st && st.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME))
                return Crafts.stillShort(dev.meowgard.core.Chat.strip(st.getHoverName().getString()));
        return false;
    }

    /** A loot display's worth: its own lore if Hypixel sends it, else what that model was worth before (0 = unknown). */
    public static int worldValue(net.minecraft.world.entity.Entity e) {
        load();
        var vals = e.getEntityData().getNonDefaultValues();
        if (vals != null) for (var v : vals)
            if (v.value() instanceof ItemStack st) {
                int c = RunTracker.crowns(st);
                if (c > 0) return c;
                var id = st.get(net.minecraft.core.component.DataComponents.ITEM_MODEL);
                return id == null ? 0 : LEARNED.getOrDefault(id.toString(), 0);
            }
        return 0;
    }

    private static void outline(GuiGraphicsExtractor g, int x, int y, int c) {
        g.fill(x - 1, y - 1, x + 17, y, c); g.fill(x - 1, y + 16, x + 17, y + 17, c);
        g.fill(x - 1, y, x, y + 16, c); g.fill(x + 16, y, x + 17, y + 16, c);
    }

    /** Menu buttons that show a crown price (the Materials "Expand" button): no value, no outline. */
    private static boolean button(ItemStack st) {
        if (Chat.strip(st.getHoverName().getString()).contains("Expand")) return true;
        var lore = st.get(net.minecraft.core.component.DataComponents.LORE);
        if (lore == null) return false;
        for (Component l : lore.lines()) { String t = l.getString(); if (t.contains("Click to") || t.contains("click to expand")) return true; }
        return false;
    }

    public static void slot(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
        var rg = Config.get().ravengard;
        if (stack == null || stack.isEmpty() || button(stack)) return;
        if (Crafts.needed(stack) || Salvage.givesWanted(stack) || Salvage.unsalvaged(stack)) outline(g, x, y, 0xFF000000 | rg.craftColor);
        int v = RunTracker.crowns(stack);
        if (v <= 0) return;
        if (rg.valuable && v >= rg.valuableMin) {
            if (!Crafts.needed(stack)) outline(g, x, y, 0xFF000000 | rg.valuableColor);
        }
        if (!rg.itemValue) return;
        Minecraft mc = Minecraft.getInstance();
        Component icon = RunTracker.crownIcon();
        var text = Component.literal("");
        if (icon != null) text.append(icon.copy());
        text.append(Component.literal("§e" + v));
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(0.5f, 0.5f);
        g.text(mc.font, text, 1, 1, 0xFFFFFFFF, true);
        g.pose().popMatrix();
    }
}
