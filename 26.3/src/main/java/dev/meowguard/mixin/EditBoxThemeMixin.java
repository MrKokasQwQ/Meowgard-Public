package dev.meowguard.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.meowguard.gui.Theme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Text fields on Meowguard' own screens get the Meowguard look. Other screens are untouched. */
@Mixin(EditBox.class)
public abstract class EditBoxThemeMixin {
    @WrapOperation(method = "extractWidgetRenderState", require = 0, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void meowguard$theme(GuiGraphicsExtractor g, RenderPipeline p, Identifier id, int x, int y, int w, int h, Operation<Void> original) {
        if (Theme.ownScreen()) Theme.field(g, x, y, w, h, ((EditBox) (Object) this).isFocused());
        else original.call(g, p, id, x, y, w, h);
    }
}
