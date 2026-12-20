package dev.meowguard.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Your own name tag in third person (vanilla hides it), not in menus' player previews. */
@Mixin(LivingEntityRenderer.class)
public class OwnNameTagMixin {
    @Inject(method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;D)Z", at = @At("RETURN"), cancellable = true)
    private void meowguard$own(LivingEntity entity, double dist, CallbackInfoReturnable<Boolean> cir) {
        Minecraft mc = Minecraft.getInstance();
        if (cir.getReturnValue() || entity != mc.player || !dev.meowguard.core.Config.get().visual.ownNameTag2) return;
        if (dev.meowguard.cosmetics.Cosmetics.gui || mc.options.getCameraType().isFirstPerson() || entity.isInvisible() || mc.gui.hud.isHidden()) return;
        cir.setReturnValue(true);
    }
}
