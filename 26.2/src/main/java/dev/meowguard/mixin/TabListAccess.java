package dev.meowguard.mixin;

import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Read-only: the tab list's header and footer (for /mg tab). */
@Mixin(PlayerTabOverlay.class)
public interface TabListAccess {
    @Accessor("header") Component meowguard$header();
    @Accessor("footer") Component meowguard$footer();
}
