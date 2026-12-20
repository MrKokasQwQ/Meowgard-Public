package dev.meowguard.mixin;

import dev.meowguard.core.Keys;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import com.mojang.blaze3d.platform.InputConstants;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Notes which mouse button went down (for the mod's own keybinds). While the Dungeon Map is open (Tab held), mouse
 * movement, scroll and clicks go to the map instead of the game (nothing is sent to the server for them).
 */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
    @Shadow @Final private Minecraft minecraft;

    @Shadow private double accumulatedDX;
    @Shadow private double accumulatedDY;

    @Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
    private void meowguard$mapTurn(double delta, CallbackInfo ci) {
        if (!dev.meowguard.ravenguard.DungeonMap.open()) return;
        dev.meowguard.ravenguard.DungeonMap.mouseMove(accumulatedDX, accumulatedDY);
        accumulatedDX = 0; accumulatedDY = 0;
        ci.cancel();
    }

    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void meowguard$mapScroll(long window, double x, double y, CallbackInfo ci) {
        if (window != minecraft.getWindow().handle() || !dev.meowguard.ravenguard.DungeonMap.open()) return;
        if (y != 0) dev.meowguard.ravenguard.DungeonMap.scroll(y);
        ci.cancel();
    }

    @Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
    private void meowguard$notePress(long window, MouseButtonInfo info, int action, CallbackInfo ci) {
        if (window == minecraft.getWindow().handle() && dev.meowguard.ravenguard.DungeonMap.open()) {
            if (action == InputConstants.PRESS) dev.meowguard.ravenguard.DungeonMap.click(info.button());
            ci.cancel();
            return;
        }
        if (action == InputConstants.PRESS && window == minecraft.getWindow().handle())
            Keys.onPress(dev.meowguard.core.Keys.KEY_LAST + 1 + info.button(), info.modifiers(), minecraft.gui.screen() != null);
    }
}
