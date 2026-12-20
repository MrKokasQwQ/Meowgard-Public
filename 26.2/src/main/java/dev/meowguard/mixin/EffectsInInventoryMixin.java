package dev.meowguard.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.EffectsInInventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** No potion effect list beside any inventory (it covers half the screen on SkyBlock). */
@Mixin(EffectsInInventory.class)
public class EffectsInInventoryMixin {
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void meowguard$hide(GuiGraphicsExtractor g, int mx, int my, CallbackInfo ci) { ci.cancel(); }

    @Inject(method = "canSeeEffects", at = @At("HEAD"), cancellable = true)
    private void meowguard$none(CallbackInfoReturnable<Boolean> cir) { cir.setReturnValue(false); }
}
