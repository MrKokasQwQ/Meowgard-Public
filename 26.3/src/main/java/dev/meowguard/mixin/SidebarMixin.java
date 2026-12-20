package dev.meowguard.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.Hud;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Team;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Ravenguard's HUD line in the sidebar without its health and stamina bars (when Vanilla Bars is on). Only what you see. */
@Mixin(Hud.class)
public class SidebarMixin {
    @WrapOperation(method = "lambda$displayScoreboardSidebar$1", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/scores/PlayerTeam;formatNameForTeam(Lnet/minecraft/world/scores/Team;Lnet/minecraft/network/chat/Component;)Lnet/minecraft/network/chat/MutableComponent;"))
    private MutableComponent meowguard$bars(Team team, Component name, Operation<MutableComponent> op) {
        MutableComponent line = op.call(team, name);
        Component out = dev.meowguard.ravenguard.VanillaBars.filterLine(team, line);
        return out instanceof MutableComponent m ? m : out.copy();
    }
}
