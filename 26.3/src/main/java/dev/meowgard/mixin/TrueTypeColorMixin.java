package dev.meowgard.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.textures.GpuTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Smooth (TTF) font glyphs are stored as white + alpha (colour pages) instead of grey-scale pages. Hypixel's
 *  Ravengard pack replaces the grey-scale text shader, which turned the menu/HUD font red with a dark red shadow for
 *  players without their own texture pack (Kokito's friend). Looks the same otherwise. */
@Mixin(targets = "com.mojang.blaze3d.font.TrueTypeGlyphProvider$Glyph$1")
public class TrueTypeColorMixin {
    @Inject(method = "isColored", at = @At("HEAD"), cancellable = true)
    private void meowgard$colored(CallbackInfoReturnable<Boolean> cir) { cir.setReturnValue(true); }

    @WrapOperation(method = "upload", at = @At(value = "INVOKE",
        target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;writeToTexture(Lcom/mojang/renderpearl/api/textures/GpuTexture;Lcom/mojang/blaze3d/platform/NativeImage;IIII)V"))
    private void meowgard$rgba(CommandEncoder enc, GpuTexture tex, NativeImage lum, int a, int b, int x, int y, Operation<Void> op) {
        int w = lum.getWidth(), h = lum.getHeight();
        try (NativeImage rgba = new NativeImage(w, h, false)) {
            for (int j = 0; j < h; j++) for (int i = 0; i < w; i++)
                rgba.setPixel(i, j, (lum.getLuminanceOrAlpha(i, j) & 255) << 24 | 0xFFFFFF);
            op.call(enc, tex, rgba, a, b, x, y);
        }
    }
}
