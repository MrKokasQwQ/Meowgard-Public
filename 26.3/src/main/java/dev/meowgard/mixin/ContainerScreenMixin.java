package dev.meowgard.mixin;

import dev.meowgard.items.ItemProtection;
import dev.meowgard.items.TooltipScroll;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Tooltip scrolling, the protected-item star, and not sending a click that would sell a protected item. */
@Mixin(AbstractContainerScreen.class)
public class ContainerScreenMixin {
    /** The wheel scrolls a tooltip that's taller than the screen. */
    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void meowgard$tooltipScroll(double mx, double my, double sx, double sy, CallbackInfoReturnable<Boolean> cir) {
        if (TooltipScroll.scroll(sy)) cir.setReturnValue(true);
    }

    @Inject(method = "extractSlot", at = @At("TAIL"))
    private void meowgard$star(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
        dev.meowgard.ravengard.ItemValues.slot(graphics, slot.getItem(), slot.x, slot.y);
        dev.meowgard.ravengard.ClassCheck.slot(graphics, slot.getItem(), slot.x, slot.y);
        dev.meowgard.ravengard.Gear.slot(graphics, slot.getItem(), slot.x, slot.y);
        ItemProtection.star(graphics, slot.getItem(), slot.x, slot.y);
    }

    /** A click on (or with) a protected item that would get rid of it isn't sent. */
    @Inject(method = "slotClicked(Lnet/minecraft/world/inventory/Slot;IILnet/minecraft/world/inventory/ContainerInput;)V", at = @At("HEAD"), cancellable = true)
    private void meowgard$protect(Slot slot, int slotId, int button, ContainerInput input, CallbackInfo ci) {
        if (ItemProtection.blockClick((AbstractContainerScreen<?>) (Object) this, slot, slotId, button, input)) ci.cancel();
    }
}
