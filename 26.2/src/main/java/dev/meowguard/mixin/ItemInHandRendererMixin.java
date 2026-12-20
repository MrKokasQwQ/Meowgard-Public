package dev.meowguard.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.meowguard.core.Config;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Viewmodel (NoFrills, GPL-3.0): position, size, rotation and swing of the item in YOUR
 * first-person view. ItemInHandRenderer only ever draws your own hands on your own screen;
 * other players see your normal third-person model, drawn by their game. Nothing is sent.
 */
@Mixin(ItemInHandRenderer.class)
public class ItemInHandRendererMixin {
    @Shadow private float mainHandHeight;
    @Shadow private float offHandHeight;
    @Shadow private float oMainHandHeight;
    @Shadow private float oOffHandHeight;

    private static Config.Visual meowguard$vm() { Config.Visual v = Config.get().visual; return v.viewmodel ? v : null; }

    @Inject(method = "submitArmWithItem", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", shift = At.Shift.AFTER))
    private void meowguard$offset(AbstractClientPlayer player, float tickProgress, float pitch, InteractionHand hand, float swingProgress, ItemStack item,
                                 float equipProgress, PoseStack matrices, SubmitNodeCollector queue, int light, CallbackInfo ci) {
        Config.Visual v = meowguard$vm();
        if (v == null || (!v.vmApplyToHand && item.isEmpty())) return;
        float x = hand == InteractionHand.MAIN_HAND ? v.vmOffsetX : -v.vmOffsetX;
        matrices.translate(x, v.vmOffsetY, v.vmOffsetZ);
    }

    @Inject(method = "submitArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V"))
    private void meowguard$transform(AbstractClientPlayer player, float tickProgress, float pitch, InteractionHand hand, float swingProgress, ItemStack item,
                                    float equipProgress, PoseStack matrices, SubmitNodeCollector queue, int light, CallbackInfo ci) {
        Config.Visual v = meowguard$vm();
        if (v == null) return;
        matrices.mulPose(Axis.XP.rotationDegrees(v.vmRotX));
        matrices.mulPose(Axis.YP.rotationDegrees(v.vmRotY));
        matrices.mulPose(Axis.ZP.rotationDegrees(v.vmRotZ));
        matrices.scale(v.vmScaleX, v.vmScaleY, v.vmScaleZ);
    }

    @Inject(method = "renderPlayerArm", at = @At("HEAD"))
    private void meowguard$handOffset(PoseStack matrices, SubmitNodeCollector queue, int light, float equipProgress, float swingProgress, HumanoidArm arm, CallbackInfo ci) {
        Config.Visual v = meowguard$vm();
        if (v == null || !v.vmApplyToHand) return;
        matrices.translate(arm == HumanoidArm.RIGHT ? v.vmOffsetX : -v.vmOffsetX, v.vmOffsetY, v.vmOffsetZ);
    }

    @Redirect(method = "swingArm", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V", ordinal = 0))
    private void meowguard$swing(PoseStack instance, float x, float y, float z) {
        Config.Visual v = meowguard$vm();
        if (v == null) instance.translate(x, y, z);
        else instance.translate(x * v.vmSwingX, y * v.vmSwingY, z * v.vmSwingZ);
    }

    @Inject(method = "shouldInstantlyReplaceVisibleItem", at = @At("HEAD"), cancellable = true)
    private void meowguard$noEquip(ItemStack from, ItemStack to, CallbackInfoReturnable<Boolean> cir) {
        Config.Visual v = meowguard$vm();
        if (v != null && v.vmNoEquipAnim) cir.setReturnValue(true);
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void meowguard$noEquipHeight(CallbackInfo ci) {
        Config.Visual v = meowguard$vm();
        if (v == null || !v.vmNoEquipAnim) return;
        mainHandHeight = 1f; offHandHeight = 1f; oMainHandHeight = 1f; oOffHandHeight = 1f;
    }
}
