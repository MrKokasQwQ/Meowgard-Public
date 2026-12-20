package dev.meowguard.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.meowguard.gui.Theme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Buttons on Meowguard' own screens get the Meowguard look instead of the grey stone one. Other screens are untouched. */
@Mixin(AbstractButton.class)
public abstract class WidgetThemeMixin {
    @WrapOperation(method = "extractDefaultSprite", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V"))
    private void meowguard$theme(GuiGraphicsExtractor g, RenderPipeline p, Identifier id, int x, int y, int w, int h, int color, Operation<Void> original) {
        AbstractWidget self = (AbstractWidget) (Object) this;
        if (Theme.ownScreen()) Theme.widget(g, x, y, w, h, self.isHoveredOrFocused(), self.active);
        else original.call(g, p, id, x, y, w, h, color);
    }
}
