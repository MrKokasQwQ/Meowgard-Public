package dev.meowguard.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.meowguard.chat.ChatTweaks;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Longer chat, kept when you leave, and repeated messages counted (see ChatTweaks). Only what your chat shows. */
@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin {
    @Shadow @Final private List<GuiMessage> allMessages;
    @Shadow @Final private List<GuiMessage.Line> trimmedMessages;

    @ModifyExpressionValue(method = {"addRecentChat", "addMessageToQueue", "addMessageToDisplayQueue"}, at = @At(value = "CONSTANT", args = "intValue=100"))
    private int meowguard$limit(int vanilla) {
        return ChatTweaks.limit(vanilla);
    }

    @Inject(method = "clearMessages", at = @At("HEAD"), cancellable = true)
    private void meowguard$keep(boolean leaving, CallbackInfo ci) {
        if (ChatTweaks.keep(leaving)) ci.cancel();
    }

    @ModifyVariable(method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V",
        at = @At("HEAD"), argsOnly = true)
    private Component meowguard$compact(Component message) {
        return ChatTweaks.compact(message, allMessages, trimmedMessages);
    }
}
