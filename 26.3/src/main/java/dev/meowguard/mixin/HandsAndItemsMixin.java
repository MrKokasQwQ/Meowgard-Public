package dev.meowguard.mixin;

import dev.meowguard.core.Config;
import net.minecraft.client.player.FirstPersonHandsAndItems;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Viewmodel "no equip animation" (26.3: held-item heights live in FirstPersonHandsAndItems). Your own view only. */
@Mixin(FirstPersonHandsAndItems.class)
public class HandsAndItemsMixin {
    @Shadow private float mainHandHeight;
    @Shadow private float offHandHeight;
    @Shadow private float oMainHandHeight;
    @Shadow private float oOffHandHeight;

    private static boolean meowguard$on() { Config.Visual v = Config.get().visual; return v.viewmodel && v.vmNoEquipAnim; }

    @Inject(method = "shouldInstantlyReplaceVisibleItem", at = @At("HEAD"), cancellable = true)
    private void meowguard$noEquip(ItemStack from, ItemStack to, LocalPlayer player, CallbackInfoReturnable<Boolean> cir) {
        if (meowguard$on()) cir.setReturnValue(true);
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void meowguard$noEquipHeight(LocalPlayer player, CallbackInfo ci) {
        if (!meowguard$on()) return;
        mainHandHeight = 1f; offHandHeight = 1f; oMainHandHeight = 1f; oOffHandHeight = 1f;
    }
}
