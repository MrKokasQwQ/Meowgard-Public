package dev.meowguard.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Meowguard' smooth fonts get a half-size shadow: the normal one is a whole pixel-block away and looks like dark lines. */
@Mixin(targets = "net.minecraft.client.gui.Font$PreparedTextBuilder")
public class FontShadowMixin {
    @ModifyExpressionValue(method = "accept(ILnet/minecraft/network/chat/Style;Lnet/minecraft/client/gui/font/glyphs/BakedGlyph;)Z",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/font/GlyphInfo;getShadowOffset()F"))
    private float meowguard$thinShadow(float offset, int index, Style style) {
        if (!(style.getFont() instanceof FontDescription.Resource r && r.id().getNamespace().equals("meowguard"))) return offset;
        // exactly one screen pixel at any GUI/HUD scale (a fraction of a pixel smears into a blurry double)
        double px = net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale()
            * (dev.meowguard.gui.Look.hudText ? dev.meowguard.gui.Look.hudScale : 1f);
        return (float) (1.0 / Math.max(1.0, px));
    }

    /** ...and a soft see-through black shadow instead of a dark copy of the text (that one traces every letter). */
    @ModifyExpressionValue(method = "accept(ILnet/minecraft/network/chat/Style;Lnet/minecraft/client/gui/font/glyphs/BakedGlyph;)Z",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Font$PreparedTextBuilder;getShadowColor(Lnet/minecraft/network/chat/Style;I)I"))
    private int meowguard$softShadow(int color, int index, Style style) {
        if (!(style.getFont() instanceof FontDescription.Resource r && r.id().getNamespace().equals("meowguard"))) return color;
        return Math.round((color >>> 24) * 0.35f) << 24;
    }
}
