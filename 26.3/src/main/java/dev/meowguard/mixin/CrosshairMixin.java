package dev.meowguard.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.meowguard.core.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Attack Helper: the crosshair (your pack's own picture, only recoloured) is grey while the attack bar loads and your
 * colour once it's full. Drawn normally instead of the inverting blend so the colour shows. Only what you see.
 */
@Mixin(Hud.class)
public class CrosshairMixin {
    @WrapOperation(method = "extractCrosshair", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void meowguard$attackColor(GuiGraphicsExtractor g, RenderPipeline pipe, Identifier sprite, int x, int y, int w, int h,
                                       Operation<Void> op) {
        var rg = Config.get().ravenguard;
        Minecraft mc = Minecraft.getInstance();
        if (!rg.attackHelper || mc.player == null || !sprite.getPath().equals("hud/crosshair")) { op.call(g, pipe, sprite, x, y, w, h); return; }
        boolean ready = mc.player.getAttackStrengthScale(0f) >= 1f;
        g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, w, h, 0xFF000000 | (ready ? rg.attackReadyColor : rg.attackLoadingColor));
    }
}
