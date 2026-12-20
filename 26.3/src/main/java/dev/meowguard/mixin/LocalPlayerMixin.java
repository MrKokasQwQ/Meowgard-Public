package dev.meowguard.mixin;

import dev.meowguard.items.ItemProtection;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The drop key on a protected item in your hand: the drop just isn't sent (26.3: MultiPlayerGameMode.dropItem). */
@Mixin(MultiPlayerGameMode.class)
public class LocalPlayerMixin {
    @Inject(method = "dropItem", at = @At("HEAD"), cancellable = true)
    private void meowguard$protect(LocalPlayer player, boolean all, CallbackInfo ci) {
        if (ItemProtection.blockDrop()) ci.cancel();
    }
}
