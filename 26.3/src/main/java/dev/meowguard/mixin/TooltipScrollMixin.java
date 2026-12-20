package dev.meowguard.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import org.joml.Vector2i;
import org.joml.Vector2ic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Tooltips move up/down with the scroll wheel (AbstractContainerScreenMixin feeds the wheel). */
@Mixin(DefaultTooltipPositioner.class)
public class TooltipScrollMixin {
    @ModifyReturnValue(method = "positionTooltip(IIIIII)Lorg/joml/Vector2ic;", at = @At("RETURN"))
    private Vector2ic meowguard$scroll(Vector2ic pos, int screenW, int screenH, int mouseX, int mouseY, int w, int h) {
        int dy = dev.meowguard.items.TooltipScroll.offset(pos.y(), w, h, screenH);
        return dy == 0 ? pos : new Vector2i(pos.x(), pos.y() + dy);
    }
}
