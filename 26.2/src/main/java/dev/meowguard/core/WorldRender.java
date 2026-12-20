package dev.meowguard.core;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

import java.util.ArrayList;
import java.util.List;

/** Things drawn in the world, called from the LevelRenderer mixin while the frame's features are submitted.
 *  Renderers get an identity "view": positions are camera-relative, the game applies the camera rotation. */
public final class WorldRender {
    public interface Renderer { void render(CameraRenderState camera, Matrix4fc view); }
    private static final List<Renderer> RENDERERS = new ArrayList<>();
    private static final Matrix4fc IDENTITY = new Matrix4f();
    private static Buffers current = new Buffers();
    private WorldRender() {}
    public static void add(Renderer r) { RENDERERS.add(r); }
    public static Buffers buffers() { return current; }
    public static void renderAll(CameraRenderState camera, SubmitNodeCollector out, Renderer... first) {
        current = new Buffers();
        for (Renderer r : first) run(r, camera);
        for (Renderer r : RENDERERS) run(r, camera);
        try { current.flush(out); } catch (Exception e) { Meow.LOG.debug("world render flush failed", e); }
    }
    private static void run(Renderer r, CameraRenderState camera) {
        try { r.render(camera, IDENTITY); } catch (Exception e) { Meow.LOG.debug("world render failed", e); }
    }
}
