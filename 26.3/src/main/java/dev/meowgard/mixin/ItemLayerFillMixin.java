package dev.meowgard.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Highlights' "Glow + fill": fills the highlighted model's own shape (its quads, see-through tint) instead of its hitbox.
 *  A highlighted display renders with our glow colour as its outline colour; that's how we know it's ours. */
@Mixin(targets = "net.minecraft.client.renderer.item.ItemStackRenderState$LayerRenderState")
public abstract class ItemLayerFillMixin {
    @Shadow private net.minecraft.client.resources.model.geometry.ItemQuads quads;   // 26.3: ItemQuads record, not a List
    @Shadow protected abstract void applyTransform(PoseStack.Pose pose);

    @Inject(method = "submit", at = @At("HEAD"))
    private void meowgard$fill(PoseStack ps, SubmitNodeCollector out, int light, int overlay, int outline, CallbackInfo ci) {
        if (outline == 0 || quads == null || quads.isEmpty()) return;
        int c = dev.meowgard.ravengard.LootHighlight.fillFor(outline);
        if (c == 0) return;
        List<BakedQuad> list = List.copyOf(quads.all());
        ps.pushPose();
        applyTransform(ps.last());
        float r = (c >> 16 & 255) / 255f, g = (c >> 8 & 255) / 255f, b = (c & 255) / 255f;
        // drawn with the model's own texture (tinted), so see-through pixels stay see-through: no flat triangles
        var atlas = list.get(0).materialInfo().sprite().atlasLocation();
        out.submitCustomGeometry(ps, RenderTypes.entityTranslucent(atlas), (pose, vc) -> {
            for (BakedQuad q : list) {
                var n = q.direction().getUnitVec3f();
                for (int i = 0; i < 4; i++) {
                    var p = q.position(i);
                    long uv = q.packedUV(i);
                    vc.addVertex(pose, p.x(), p.y(), p.z()).setColor(r, g, b, 0.55f)
                        .setUv(net.minecraft.client.model.geom.builders.UVPair.unpackU(uv), net.minecraft.client.model.geom.builders.UVPair.unpackV(uv))
                        .setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(0xF000F0)
                        .setNormal(pose, n.x(), n.y(), n.z());
                }
            }
        });
        ps.popPose();
    }
}
