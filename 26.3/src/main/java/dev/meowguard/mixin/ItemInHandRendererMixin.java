package dev.meowguard.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.meowguard.core.Config;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Viewmodel (NoFrills, GPL-3.0): position, size, rotation and swing of the item in YOUR
 * first-person view (26.3: FirstPersonHandsAndItemsRenderer). Only your own hands on your own screen. Nothing is sent.
 */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public class ItemInHandRendererMixin {
    private static Config.Visual meowguard$vm() { Config.Visual v = Config.get().visual; return v.viewmodel ? v : null; }

    @Inject(method = "submitArmWithItem", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", shift = At.Shift.AFTER))
    private void meowguard$offset(PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands, float tickProgress, float pitch, InteractionHand hand,
                                 float swingProgress, ItemStack item, float equipProgress, PoseStack matrices, SubmitNodeCollector queue, int light, CallbackInfo ci) {
        Config.Visual v = meowguard$vm();
        if (v == null || (!v.vmApplyToHand && item.isEmpty())) return;
        float x = hand == InteractionHand.MAIN_HAND ? v.vmOffsetX : -v.vmOffsetX;
        matrices.translate(x, v.vmOffsetY, v.vmOffsetZ);
    }

    @Inject(method = "submitArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"))
    private void meowguard$transform(PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands, float tickProgress, float pitch, InteractionHand hand,
                                    float swingProgress, ItemStack item, float equipProgress, PoseStack matrices, SubmitNodeCollector queue, int light, CallbackInfo ci) {
        Config.Visual v = meowguard$vm();
        if (v == null) return;
        matrices.rotate(Axis.XP.rotationDegrees(v.vmRotX));
        matrices.rotate(Axis.YP.rotationDegrees(v.vmRotY));
        matrices.rotate(Axis.ZP.rotationDegrees(v.vmRotZ));
        matrices.scale(v.vmScaleX, v.vmScaleY, v.vmScaleZ);
    }

    @Inject(method = "renderPlayerArm", at = @At("HEAD"))
    private void meowguard$handOffset(PoseStack matrices, SubmitNodeCollector queue, int light, float equipProgress, float swingProgress, HumanoidArm arm,
                                      PlayerRenderState player, CallbackInfo ci) {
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
}
