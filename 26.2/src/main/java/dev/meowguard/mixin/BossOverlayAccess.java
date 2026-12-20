package dev.meowguard.mixin;

import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.gui.components.LerpingBossEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;
import java.util.UUID;

/** Read-only: the boss bars on screen (for /mg tab). */
@Mixin(BossHealthOverlay.class)
public interface BossOverlayAccess {
    @Accessor("events") Map<UUID, LerpingBossEvent> meowguard$events();
}
