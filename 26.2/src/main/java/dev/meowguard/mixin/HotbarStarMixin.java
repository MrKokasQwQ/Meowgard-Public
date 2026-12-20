package dev.meowguard.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The protected-item star on your hotbar. */
@Mixin(Hud.class)
public class HotbarStarMixin {
    @Inject(method = "extractSlot", at = @At("TAIL"))
    private void meowguard$star(GuiGraphicsExtractor graphics, int x, int y, net.minecraft.client.DeltaTracker delta, Player player, net.minecraft.world.item.ItemStack stack, int seed, CallbackInfo ci) {
        dev.meowguard.items.ItemProtection.star(graphics, stack, x, y);
    }
}
