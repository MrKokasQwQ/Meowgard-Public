package dev.meowguard.mixin;

import dev.meowguard.core.WorldRender;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While the world's features are submitted: the loot highlighter. */
@Mixin(LevelRenderer.class)
public class LevelRendererMixin {
    @Inject(method = "submitFeatures", at = @At("HEAD"))
    private void meowguard$features(LevelRenderState state, SubmitNodeCollector out, boolean outline, CallbackInfo ci) {
        WorldRender.renderAll(state.cameraRenderState, out);
    }
}
