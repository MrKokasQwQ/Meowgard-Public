package dev.meowguard.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.meowguard.core.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Viewmodel swing speed / no-Haste (NoFrills). Only for YOUR player on YOUR screen: the swing
 * length is just the arm animation your client plays; the server never reads it.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    private boolean meowguard$self() {
        return Config.get().visual.viewmodel && (Object) this == Minecraft.getInstance().player;
    }

    @ModifyExpressionValue(method = "getModifiedSwingDuration", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/effect/MobEffectUtil;hasDigSpeed(Lnet/minecraft/world/entity/LivingEntity;)Z"))
    private boolean meowguard$noHaste(boolean original) {
        return (meowguard$self() && Config.get().visual.vmNoHaste) ? false : original;
    }

    @ModifyExpressionValue(method = "getModifiedSwingDuration", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;hasEffect(Lnet/minecraft/core/Holder;)Z"))
    private boolean meowguard$noFatigue(boolean original) {
        return (meowguard$self() && Config.get().visual.vmNoHaste) ? false : original;
    }

    @ModifyReturnValue(method = "getModifiedSwingDuration", at = @At("RETURN"))
    private int meowguard$swingSpeed(int original) {
        if (!meowguard$self()) return original;
        Config.Visual v = Config.get().visual;
        if (v.vmNoBowSwing && ((LivingEntity) (Object) this).isHolding(Items.BOW)) return 0;
        return v.vmSwingSpeed > 0 ? v.vmSwingSpeed : original;
    }
}
