package dev.meowguard.mixin;

import dev.meowguard.cosmetics.Cosmetics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Marks the inventory/settings player preview, so the pet sits still there instead of trailing. */
@Mixin(InventoryScreen.class)
public class InventoryPreviewMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;", at = @At("HEAD"))
    private static void meowguard$guiOn(LivingEntity entity, CallbackInfoReturnable<EntityRenderState> cir) { Cosmetics.gui = true; }

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;", at = @At("RETURN"))
    private static void meowguard$guiOff(LivingEntity entity, CallbackInfoReturnable<EntityRenderState> cir) { Cosmetics.gui = false; }
}
