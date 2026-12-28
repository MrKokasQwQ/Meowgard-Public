package dev.meowgard.mixin;

import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.entity.DisplayRenderer;
import net.minecraft.client.renderer.entity.state.TextDisplayEntityRenderState;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Mob health bars: swaps the 10 squares above a mob for MobBars' smooth bar while it is drawn (your screen only). */
@Mixin(DisplayRenderer.TextDisplayRenderer.class)
public class TextDisplayRendererMixin {
    @Shadow @Final private Font font;

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Display$TextDisplay;Lnet/minecraft/client/renderer/entity/state/TextDisplayEntityRenderState;F)V", at = @At("TAIL"))
    private void meowgard$mobBar(Display.TextDisplay d, TextDisplayEntityRenderState state, float pt, CallbackInfo ci) {
        if (state.cachedInfo != null) state.cachedInfo = dev.meowgard.ravengard.MobBars.replace(d, state.cachedInfo, font);
    }
}
