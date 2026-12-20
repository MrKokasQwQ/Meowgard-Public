package dev.meowguard.core;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** 26.2 dropped MultiBufferSource: world drawing is recorded here (camera-relative) and handed to the frame's SubmitNodeCollector. */
public final class Buffers {
    private final Map<RenderType, Rec> types = new LinkedHashMap<>();
    private final List<Consumer<SubmitNodeCollector>> texts = new ArrayList<>();

    public VertexConsumer getBuffer(RenderType type) { return types.computeIfAbsent(type, k -> new Rec()); }
    public void endBatch() {}

    /** Text drawn with the given pose (already camera-relative, billboarded by the caller). */
    public void text(PoseStack ps, String text, float x, float y, int color, int background, boolean seeThrough) {
        var seq = Component.literal(text).getVisualOrderText();
        texts.add(out -> out.submitText(ps, x, y, seq, false, seeThrough ? Font.DisplayMode.SEE_THROUGH : Font.DisplayMode.NORMAL,
            color, background, 0xF000F0, 0));
    }

    void flush(SubmitNodeCollector out) {
        PoseStack ps = new PoseStack();
        for (var e : types.entrySet()) {
            Rec r = e.getValue();
            if (!r.ops.isEmpty()) out.submitCustomGeometry(ps, e.getKey(), (pose, vc) -> { for (var op : r.ops) op.accept(vc); });
        }
        for (var t : texts) t.accept(out);
    }

    private static final class Rec implements VertexConsumer {
        final List<Consumer<VertexConsumer>> ops = new ArrayList<>();
        @Override public VertexConsumer addVertex(float x, float y, float z) { ops.add(v -> v.addVertex(x, y, z)); return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { ops.add(v -> v.setColor(r, g, b, a)); return this; }
        @Override public VertexConsumer setColor(int argb) { ops.add(v -> v.setColor(argb)); return this; }
        @Override public VertexConsumer setUv(float u, float w) { ops.add(v -> v.setUv(u, w)); return this; }
        @Override public VertexConsumer setUv1(int u, int w) { ops.add(v -> v.setUv1(u, w)); return this; }
        @Override public VertexConsumer setUv2(int u, int w) { ops.add(v -> v.setUv2(u, w)); return this; }
        @Override public VertexConsumer setUv3(float u, float w) { ops.add(v -> v.setUv3(u, w)); return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { ops.add(v -> v.setNormal(x, y, z)); return this; }
        @Override public VertexConsumer setLineWidth(float w) { ops.add(v -> v.setLineWidth(w)); return this; }
    }

    static Minecraft mc() { return Minecraft.getInstance(); }
}
