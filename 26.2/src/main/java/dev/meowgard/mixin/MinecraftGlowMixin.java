package dev.meowgard.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Highlights' "Glow" style: loot / mob displays get the game's own outline, on your screen only. */
@Mixin(Minecraft.class)
public class MinecraftGlowMixin {
    @ModifyReturnValue(method = "shouldEntityAppearGlowing", at = @At("RETURN"))
    private boolean meowgard$glow(boolean glowing, Entity e) {
        return glowing || dev.meowgard.ravengard.LootHighlight.GLOW.containsKey(e.getId())
            || dev.meowgard.ravengard.TeammateGlow.GLOW.contains(e.getId());
    }
}
