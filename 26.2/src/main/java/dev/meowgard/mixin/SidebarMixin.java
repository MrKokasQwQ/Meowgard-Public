package dev.meowgard.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.Hud;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Team;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Ravengard's HUD line in the sidebar without its health and stamina bars (when Vanilla Bars is on). Only what you see. */
@Mixin(Hud.class)
public class SidebarMixin {
    @WrapOperation(method = "lambda$displayScoreboardSidebar$1", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/scores/PlayerTeam;formatNameForTeam(Lnet/minecraft/world/scores/Team;Lnet/minecraft/network/chat/Component;)Lnet/minecraft/network/chat/MutableComponent;"))
    private MutableComponent meowgard$bars(Team team, Component name, Operation<MutableComponent> op) {
        MutableComponent line = op.call(team, name);
        if (dev.meowgard.ravengard.DungeonMap.hidesHypixelMinimap() && dev.meowgard.ravengard.DungeonMap.minimapLine(line.getString()))
            return Component.empty();
        Component out = dev.meowgard.ravengard.AbilityHud.hideIcons(dev.meowgard.ravengard.VanillaBars.filterLine(team, line));
        return out instanceof MutableComponent m ? m : out.copy();
    }

    /** The right-hand score text can carry map glyphs too: blank it the same way. */
    @WrapOperation(method = "lambda$displayScoreboardSidebar$1", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/scores/PlayerScoreEntry;formatValue(Lnet/minecraft/network/chat/numbers/NumberFormat;)Lnet/minecraft/network/chat/MutableComponent;"))
    private MutableComponent meowgard$value(net.minecraft.world.scores.PlayerScoreEntry e, net.minecraft.network.chat.numbers.NumberFormat f, Operation<MutableComponent> op) {
        MutableComponent v = op.call(e, f);
        if (dev.meowgard.ravengard.DungeonMap.hidesHypixelMinimap() && dev.meowgard.ravengard.DungeonMap.minimapLine(v.getString()))
            return Component.empty();
        return v;
    }
}
