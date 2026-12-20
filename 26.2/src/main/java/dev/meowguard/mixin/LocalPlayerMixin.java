package dev.meowguard.mixin;

import dev.meowguard.items.ItemProtection;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The drop key on a protected item in your hand: the drop just isn't sent. */
@Mixin(LocalPlayer.class)
public class LocalPlayerMixin {
    @Inject(method = "drop", at = @At("HEAD"), cancellable = true)
    private void meowguard$protect(boolean all, CallbackInfoReturnable<Boolean> cir) {
        if (ItemProtection.blockDrop()) cir.setReturnValue(false);
    }
}
