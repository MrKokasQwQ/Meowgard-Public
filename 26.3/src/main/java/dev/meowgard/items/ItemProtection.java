package dev.meowgard.items;

import dev.meowgard.core.Chat;
import dev.meowgard.core.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Item protection (from Meowtils): a key marks the item under the mouse (or in your hand) by the uuid Hypixel puts
 * in its custom data. Protected items get a small star and can't be dropped or sold to an NPC. It works by not sending the click or drop at all; nothing is faked.
 */
public final class ItemProtection {
    private ItemProtection() {}

    private static long lastWarn;

    /** The item's uuid from its custom data, remembered per stack (read again only when its data changes). */
    private static final java.util.Map<ItemStack, Object[]> CACHE = new java.util.WeakHashMap<>();

    public static String uuid(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return "";
        net.minecraft.world.item.component.CustomData data = stack.getComponents().get(DataComponents.CUSTOM_DATA);
        if (data == null) return "";
        Object[] hit = CACHE.get(stack);
        if (hit != null && hit[0] == data) return (String) hit[1];
        String uuid;
        try { uuid = data.copyTag().getString("uuid").orElse(""); } catch (Exception e) { uuid = ""; }
        CACHE.put(stack, new Object[]{data, uuid});
        return uuid;
    }

    public static boolean isProtected(ItemStack stack) {
        Config.Misc m = Config.get().misc;
        // materials of a tracked craft are protected too, unless you unprotected that one with the key
        if (dev.meowgard.ravengard.Crafts.needed(stack) && !m.craftUnprotected.contains(uuid(stack))) return true;
        if (!m.protection || m.protectedItems.isEmpty() || stack == null || stack.isEmpty()) return false;
        String uuid = uuid(stack);
        return !uuid.isEmpty() && m.protectedItems.contains(uuid);
    }

    /** The keybind: the hovered item in a menu, or the one in your hand. */
    public static void toggle(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return;
        String uuid = uuid(stack);
        String name = stack.getHoverName().getString();
        if (uuid.isEmpty()) {
            Chat.info("§c" + name + " §chas no uuid, so it can't be protected");
            return;
        }
        Config.Misc m = Config.get().misc;
        if (dev.meowgard.ravengard.Crafts.needed(stack)) {
            if (m.craftUnprotected.remove(uuid)) Chat.info("§a" + name + " §ais protected again §7(craft material)");
            else { m.craftUnprotected.add(uuid); Chat.info("§e" + name + " §eis no longer protected §7(craft material)"); }
            Config.save();
            return;
        }
        if (m.protectedItems.remove(uuid)) Chat.info("§e" + name + " §eis no longer protected");
        else {
            m.protectedItems.add(uuid);
            Chat.info("§a" + name + " §ais protected §7(can't be dropped or sold)");
        }
        Config.save();
    }

    /** A click in a menu, before it's sent. True = don't send it. */
    public static boolean blockClick(AbstractContainerScreen<?> screen, Slot slot, int slotId, int button, ContainerInput input) {
        Config.Misc m = Config.get().misc;
        if (!m.protection || m.protectedItems.isEmpty()) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return false;
        ItemStack carried = screen.getMenu().getCarried();
        // dropping what you hold by clicking outside the menu
        if (slot == null || slotId == -999) return isProtected(carried) && warn(carried);
        ItemStack item = slot.getItem();
        boolean mine = slot.container instanceof Inventory;
        if (input == ContainerInput.THROW && isProtected(item)) return warn(item);
        if (!risky(screen)) return false;
        if (mine && isProtected(item)) return warn(item);                    // clicking it sells it, or moves it into the trade/auction
        if (!mine && isProtected(carried)) return warn(carried);             // putting it down in the trade/auction slot
        if (input == ContainerInput.SWAP) {                                   // number key: your hotbar item into the hovered slot
            ItemStack hot = button == 40 ? mc.player.getOffhandItem() : button >= 0 && button < 9 ? mc.player.getInventory().getItem(button) : ItemStack.EMPTY;
            if (!mine && isProtected(hot)) return warn(hot);
        }
        return false;
    }

    /** The drop key with the item in your hand (no menu open). True = don't drop it. */
    public static boolean blockDrop() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && isProtected(mc.player.getMainHandItem()) && warn(mc.player.getMainHandItem());
    }

    /** Menus where clicking your own item gets rid of it: NPC shops, trades, the auction house, salvaging. */
    private static boolean risky(AbstractContainerScreen<?> screen) {
        String title = screen.getTitle().getString();
        if (title.startsWith("You    ") || title.contains("Auction") || title.contains("Salvage")) return true;
        for (Slot s : screen.getMenu().slots) {
            if (s.container instanceof Inventory || !s.hasItem()) continue;
            ItemStack st = s.getItem();
            if (st.getHoverName().getString().equals("Sell Item")) return true;
            ItemLore lore = st.getComponents().get(DataComponents.LORE);
            if (lore != null) for (var line : lore.lines()) {
                String l = line.getString();
                if (l.contains("Click to buyback") || l.contains("to sell")) return true;
            }
        }
        return false;
    }

    private static boolean warn(ItemStack stack) {
        long now = System.currentTimeMillis();
        if (now - lastWarn > 1500) {
            lastWarn = now;
            Chat.info("§c" + stack.getHoverName().getString() + " §cis protected §7(press your protect key on it to unprotect)");
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) mc.player.playSound(SoundEvents.VILLAGER_NO, 0.6f, 1f);
        }
        return true;
    }

    /** The small star in the bottom right corner of a protected item, in menus and the hotbar. */
    public static void star(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
        if (!Config.get().misc.protectStar || !isProtected(stack)) return;
        var font = Minecraft.getInstance().font;
        g.pose().pushMatrix();
        g.pose().translate(x + 10.5f, y + 10f);
        g.pose().scale(0.65f, 0.65f);
        g.text(font, "★", 0, 0, 0xFFFFC400, true);
        g.pose().popMatrix();
    }
}
