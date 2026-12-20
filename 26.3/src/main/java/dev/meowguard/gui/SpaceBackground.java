package dev.meowguard.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;

/** The space picture inside the Meowguard menu boxes (an original, generated image shipped in the jar). */
public final class SpaceBackground {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("meowguard", "textures/gui/space.png");
    private static final int TW = 1280, TH = 720;

    private SpaceBackground() {}

    /** Fills the box at [x], [y] ([w] x [h]) with the picture, cropped to fit and smoothly scaled. */
    public static void draw(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        cover(g, TEXTURE, TW, TH, x, y, w, h);
    }

    /** The space picture for the box, showing only inside the clip box. */
    public static void draw(GuiGraphicsExtractor g, int x, int y, int w, int h, int cx, int cy, int cw, int ch) {
        cover(g, TEXTURE, TW, TH, x, y, w, h, cx, cy, cw, ch);
    }

    public static void draw(GuiGraphicsExtractor g, int x, int y, int w, int h, int cx, int cy, int cw, int ch, int alpha) {
        cover(g, TEXTURE, TW, TH, x, y, w, h, cx, cy, cw, ch, alpha);
    }

    /** Any picture ([tw] x [th]) filling the box, cropped to fit and smoothly scaled. */
    public static void cover(GuiGraphicsExtractor g, Identifier TEXTURE, int TW, int TH, int x, int y, int w, int h) {
        cover(g, TEXTURE, TW, TH, x, y, w, h, x, y, w, h);
    }

    /** The same, but only the part inside the clip box shows (lines up with other parts of the same box). [alpha] 0-255. */
    public static void cover(GuiGraphicsExtractor g, Identifier TEXTURE, int TW, int TH, int x, int y, int w, int h, int cx, int cy, int cw, int ch) {
        cover(g, TEXTURE, TW, TH, x, y, w, h, cx, cy, cw, ch, 255);
    }

    public static void cover(GuiGraphicsExtractor g, Identifier TEXTURE, int TW, int TH, int x, int y, int w, int h, int cx, int cy, int cw, int ch, int alpha) {
        float s = Math.max(w / (float) TW, h / (float) TH);
        float uw = w / s, vh = h / s;
        g.enableScissor(cx, cy, cx + cw, cy + ch);
        g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, TEXTURE, x, y, (TW - uw) / 2, (TH - vh) / 2, w, h,
            Math.round(uw), Math.round(vh), TW, TH, (Math.max(0, Math.min(255, alpha)) << 24) | 0xFFFFFF);
        g.disableScissor();
    }

    /** A picture drawn at [x], [y], [w] x [h], smoothly scaled. */
    public static void image(GuiGraphicsExtractor g, Identifier id, float x, float y, float w, float h) {
        AbstractTexture t = Minecraft.getInstance().getTextureManager().getTexture(id);
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(w / 64f, h / 64f);
        g.blit(t.getTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR), 0, 0, 64, 64, 0f, 1f, 0f, 1f);
        g.pose().popMatrix();
    }
}
