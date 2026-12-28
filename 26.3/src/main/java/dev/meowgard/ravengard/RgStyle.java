package dev.meowgard.ravengard;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;

/**
 * One look for every Ravengard HUD box (his wish: everything should match Ravengard, not each feature its own colours):
 * Ravengard's own item tooltip frame (its pack restyles the vanilla one), its icon glyphs, one palette, thin bars.
 * Idea from mooncake39's Ravenguard (MIT, HudStyle).
 */
public final class RgStyle {
    private RgStyle() {}

    public static final int TEXT = 0xFFFFFFFF, MUTED = 0xFF9A9AA8, GOLD = 0xFFFFC83D, RED = 0xFFFF5A46, DARK_RED = 0xFFB03A2E,
        BLUE = 0xFF3F9FFF, GREEN = 0xFF5FEC7B, EMPTY = 0x60000000;
    private static final FontDescription ICONS = new FontDescription.Resource(Identifier.fromNamespaceAndPath("hypixel_ravengard", "ravengard"));

    /** Ravengard's tooltip frame around a box of content w x h at x, y. */
    public static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        TooltipRenderUtil.extractTooltipBackground(g, x, y, w, h, null);
    }

    /** A glyph from Ravengard's own icon font (e.g. \uE002 hourglass). */
    public static MutableComponent icon(String ch) { return Component.literal(ch).withStyle(s -> s.withFont(ICONS)); }

    /** Thin progress bar: dark empty part, coloured filled part. */
    public static void bar(GuiGraphicsExtractor g, int x, int y, int w, int h, float progress, int col) {
        g.fill(x, y, x + w, y + h, EMPTY);
        int f = Math.round(w * Math.max(0, Math.min(1, progress)));
        if (f > 0) g.fill(x, y, x + f, y + h, col);
    }

    public static void text(GuiGraphicsExtractor g, Component t, int x, int y, int col) { g.text(font(), t, x, y, col, true); }
    public static void text(GuiGraphicsExtractor g, String t, int x, int y, int col) { g.text(font(), t, x, y, col, true); }
    public static Font font() { return Minecraft.getInstance().font; }

    /** Eases a shown value toward its target so numbers and bars glide instead of jumping. */
    public static float glide(float shown, float target) {
        return Math.abs(target - shown) < 0.002f ? target : shown + (target - shown) * 0.25f;
    }
}
