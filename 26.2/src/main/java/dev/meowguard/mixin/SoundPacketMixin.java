package dev.meowguard.mixin;

import dev.meowguard.debug.SoundLog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Reads incoming sound packets for /mg sounds (TAIL: only reached on the main thread). Changes nothing. */
@Mixin(ClientPacketListener.class)
public class SoundPacketMixin {
    @Inject(method = "handleSoundEvent", at = @At("TAIL"))
    private void meowguard$sound(ClientboundSoundPacket p, CallbackInfo ci) {
        SoundLog.heard(p.getSound(), p.getX(), p.getY(), p.getZ(), null);
    }

    @Inject(method = "handleParticleEvent", at = @At("TAIL"))
    private void meowguard$particle(net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket p, CallbackInfo ci) {
        SoundLog.particle(p.getParticle(), p.getX(), p.getY(), p.getZ(), p.getCount());
    }

    @Inject(method = "handleSoundEntityEvent", at = @At("TAIL"))
    private void meowguard$entitySound(ClientboundSoundEntityPacket p, CallbackInfo ci) {
        var level = Minecraft.getInstance().level;
        Entity e = level == null ? null : level.getEntity(p.getId());
        if (e != null) SoundLog.heard(p.getSound(), e.getX(), e.getY(), e.getZ(), e);
    }
}
