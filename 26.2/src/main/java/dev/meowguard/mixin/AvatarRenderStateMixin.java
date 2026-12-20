package dev.meowguard.mixin;

import dev.meowguard.cosmetics.Cosmetics;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** What your own player wears in this render (null for everyone else), for the cosmetics. */
@Mixin(AvatarRenderState.class)
public class AvatarRenderStateMixin implements Cosmetics.Me {
    @Unique private Cosmetics.Look meowguard$look;

    @Override public Cosmetics.Look meowguard$look() { return meowguard$look; }
    @Override public void meowguard$setLook(Cosmetics.Look look) { meowguard$look = look; }
    @Unique private float[] meowguard$pet;
    @Override public float[] meowguard$pet() { return meowguard$pet; }
    @Override public void meowguard$setPet(float[] pet) { meowguard$pet = pet; }
}
