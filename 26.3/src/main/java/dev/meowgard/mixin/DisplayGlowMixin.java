package dev.meowgard.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The outline colour of a highlighted display (Highlights' "Glow" style). */
@Mixin(Display.class)
public class DisplayGlowMixin {
    @ModifyReturnValue(method = "getTeamColor", at = @At("RETURN"))
    private int meowgard$glowColour(int c) {
        Integer ours = dev.meowgard.ravengard.LootHighlight.GLOW.get(((Display) (Object) this).getId());
        return ours == null ? c : ours;
    }
}
