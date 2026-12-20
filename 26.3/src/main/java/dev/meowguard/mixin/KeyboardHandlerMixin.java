package dev.meowguard.mixin;

import dev.meowguard.core.Keys;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import com.mojang.blaze3d.platform.InputConstants;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Only notes which key went down (for the mod's own keybinds); never cancels or changes anything. */
@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerMixin {
    @Shadow @Final private Minecraft minecraft;

    @Inject(method = "keyPress", at = @At("HEAD"))
    private void meowguard$notePress(long window, int action, KeyEvent event, CallbackInfo ci) {
        if (action == InputConstants.PRESS && window == minecraft.getWindow().handle())
            Keys.onPress(event.key(), event.modifiers(), minecraft.gui.screen() != null);
    }
}
