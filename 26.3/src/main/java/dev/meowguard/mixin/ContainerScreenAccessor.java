package dev.meowguard.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The slot under the mouse in a menu (for the protect key). */
@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenAccessor {
    @Accessor("hoveredSlot")
    Slot meowguard$hoveredSlot();

    @Accessor("leftPos")
    int meowguard$left();

    @Accessor("topPos")
    int meowguard$top();
}
