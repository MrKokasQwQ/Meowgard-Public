package dev.meowguard.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.gui.font.FontTexture;
import net.minecraft.client.renderer.texture.AbstractTexture;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Smooth (TTF) font pages are sampled smoothly, so the HUD/menu font isn't jagged when scaled.
 *  Only grey-scale pages (TTF fonts); the game's own pixel font stays sharp. */
@Mixin(FontTexture.class)
public abstract class FontTextureMixin extends AbstractTexture {
    @Shadow @Final private boolean colored;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void meowguard$smooth(CallbackInfo ci) {
        if (!colored) this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
    }
}
