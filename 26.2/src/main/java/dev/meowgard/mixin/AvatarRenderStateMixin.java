package dev.meowgard.mixin;

import dev.meowgard.cosmetics.Cosmetics;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** What your own player wears in this render (null for everyone else), for the cosmetics. */
@Mixin(AvatarRenderState.class)
public class AvatarRenderStateMixin implements Cosmetics.Me {
    @Unique private Cosmetics.Look meowgard$look;

    @Override public Cosmetics.Look meowgard$look() { return meowgard$look; }
    @Override public void meowgard$setLook(Cosmetics.Look look) { meowgard$look = look; }
    @Unique private float[] meowgard$pet;
    @Override public float[] meowgard$pet() { return meowgard$pet; }
    @Override public void meowgard$setPet(float[] pet) { meowgard$pet = pet; }
}
