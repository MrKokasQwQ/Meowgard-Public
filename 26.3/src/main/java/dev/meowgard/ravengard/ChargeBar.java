package dev.meowgard.ravengard;

import dev.meowgard.core.Config;
import dev.meowgard.core.Hud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;

/** Bow draw bar (HUD rg_charge, default under the crosshair): fills over the 1 s draw, turns green when fully drawn. */
public final class ChargeBar {
    private ChargeBar() {}
    private static float shown;

    public static void register() {
        Hud.Element e = Hud.add("rg_charge", "Bow Charge", 220, 140, () -> Config.get().ravengard.bowCharge && (Hud.editing || RunTracker.inRun()), ChargeBar::draw);
        e.centered = true;
    }

    private static int[] draw(GuiGraphicsExtractor g, boolean preview) {
        Minecraft mc = Minecraft.getInstance();
        float p;
        if (preview) p = 0.6f;
        else {
            if (mc.player == null || !mc.player.isUsingItem()) { shown = 0; return null; }
            var item = mc.player.getUseItem().getItem();
            if (!(item instanceof BowItem) && !(item instanceof CrossbowItem)) { shown = 0; return null; }
            p = Math.min(1, mc.player.getTicksUsingItem() / 20f);
        }
        shown = preview ? p : RgStyle.glide(shown, p);
        RgStyle.bar(g, 0, 0, 40, 3, shown, p >= 1 ? RgStyle.GREEN : RgStyle.GOLD);
        return new int[]{40, 3};
    }
}
