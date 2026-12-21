package dev.meowgard.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The slot under the mouse in a menu (for the protect key). */
@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenAccessor {
    @Accessor("hoveredSlot")
    Slot meowgard$hoveredSlot();

    @Accessor("leftPos")
    int meowgard$left();

    @Accessor("topPos")
    int meowgard$top();
}
