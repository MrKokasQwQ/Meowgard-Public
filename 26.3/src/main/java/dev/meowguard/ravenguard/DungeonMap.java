package dev.meowguard.ravenguard;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.meowguard.core.Chat;
import dev.meowguard.core.Config;
import dev.meowguard.core.SeeThroughBoxRenderer;
import dev.meowguard.core.WorldRender;
import dev.meowguard.mixin.TabListAccess;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.PriorityQueue;

/**
 * Clickable dungeon map. Ravenguard's map picture (server pack tiles, 1 pixel = 1 block, map pixel = world + 256,
 * lined up from Kokito's /mg pos screenshots) is drawn by us while Tab is held in a dungeon; the mouse moves a cursor
 * instead of the camera, scroll zooms, left click picks a destination, right click clears it. The fastest path
 * (A* on the picture: light = floor, dark = wall but still allowed at a high cost because the picture has wrong walls)
 * shows on the big map, on our small map HUD and optionally as a line in the world. Reads only; sends nothing.
 */
public final class DungeonMap {
    private static final Identifier TEX = Identifier.fromNamespaceAndPath("meowguard", "rg_map");
    private static final int N = 512, OFF = 256;
    private static String loaded;           // "crypt" / "ruins"
    private static float[] cost;            // per pixel, <0 = blocked
    private static int destX = -1, destZ = -1, lastFrom = -1, lastDest = -1;
    private static int[] path = new int[0]; // map pixel indices, player -> destination
    private static double curX = Double.NaN, curY, zoom = 1, viewX = N / 2.0, viewZ = N / 2.0;
    private static int ticks;

    public static void init() {
        WorldRender.add(DungeonMap::renderWorld);
        HudElementRegistry.replaceElement(VanillaHudElements.PLAYER_LIST, old -> (g, delta) -> {
            if (open()) drawBig(g); else old.extractRenderState(g, delta);
        });
        dev.meowguard.core.Hud.add("rg_minimap", "Map Path", 4, 40, () -> on() && loaded != null && destX >= 0, DungeonMap::drawSmall);
    }

    static boolean on() { return Config.get().ravenguard.map && RunTracker.inRun(); }

    /** Tab held in a dungeon with the map loaded, no menu open. */
    public static boolean open() {
        Minecraft mc = Minecraft.getInstance();
        boolean o = on() && loaded != null && mc.gui.screen() == null && mc.options.keyPlayerList.isDown();
        if (!o) curX = Double.NaN;
        return o;
    }

    // ------------------------------------------------------------------ tick: which map, path

    public static void tick(Minecraft mc) {
        if (mc.player == null || ++ticks % 10 != 0) return;
        if (!on()) { if (loaded != null) { loaded = null; destX = -1; path = new int[0]; } return; }
        if (ticks % 40 == 0 || loaded == null) {
            String which = which(mc);
            if (which != null && !which.equals(loaded)) load(mc, which);
        }
        if (loaded == null || destX < 0) return;
        int px = cell(mc.player.getX()), pz = cell(mc.player.getZ());
        if (Math.abs(px - destX) <= 2 && Math.abs(pz - destZ) <= 2) {
            destX = -1; path = new int[0];
            Chat.info("You're there.");
            return;
        }
        int from = pz * N + px, dest = destZ * N + destX;
        if (from != lastFrom || dest != lastDest) { path = find(from, dest); lastFrom = from; lastDest = dest; }
    }

    private static int cell(double v) { return Math.max(0, Math.min(N - 1, (int) Math.floor(v) + OFF)); }

    /** Gametest only. */
    public static String testForce;

    private static String which(Minecraft mc) {
        if (testForce != null) return testForce;
        Component h = ((TabListAccess) mc.gui.hud.getTabList()).meowguard$header();
        if (h == null) return null;
        String s = h.getString();
        if (s.indexOf('\ue110') >= 0) return "crypt";
        if (s.indexOf('\uf25d') >= 0) return "ruins";
        return null;
    }

    private static void load(Minecraft mc, String which) {
        NativeImage img = new NativeImage(N, N, true);
        try {
            for (int a = 0; a < 2; a++) for (int b = 0; b < 3; b++) {
                var res = mc.getResourceManager().getResource(Identifier.fromNamespaceAndPath("hypixel_ravengard",
                    "textures/ui/minimap/" + which + "/" + a + "_" + b + ".png"));
                if (res.isEmpty()) { img.close(); return; }
                try (InputStream in = res.get().open(); NativeImage t = NativeImage.read(in)) {
                    for (int y = 0; y < t.getHeight(); y++) for (int x = 0; x < t.getWidth(); x++) {
                        int mx = a * 256 + x, my = b * 256 - 128 + y;
                        if (mx >= 0 && mx < N && my >= 0 && my < N) img.setPixel(mx, my, t.getPixel(x, y));
                    }
                }
            }
        } catch (Exception e) { img.close(); return; }
        cost = new float[N * N];
        for (int i = 0; i < N * N; i++) {
            int c = img.getPixel(i % N, i / N);
            int al = c >>> 24, r = c >> 16 & 255, g = c >> 8 & 255, bl = c & 255;
            if (al < 128) cost[i] = -1;
            else if ((r + g + bl) / 3 >= 95 || r > 150 && bl < 100) cost[i] = 1;   // floor, doors
            else cost[i] = 25;                                                     // wall on the picture
        }
        mc.getTextureManager().register(TEX, new DynamicTexture(() -> "meowguard map", img));
        loaded = which;
        destX = -1; path = new int[0];
    }

    // ------------------------------------------------------------------ A*

    private static int[] find(int from, int dest) {
        float[] g = new float[N * N];
        Arrays.fill(g, Float.MAX_VALUE);
        int[] prev = new int[N * N];
        PriorityQueue<long[]> open = new PriorityQueue<>((p, q) -> Long.compare(p[0], q[0]));
        g[from] = 0;
        int dx0 = dest % N, dz0 = dest / N;
        open.add(new long[]{0, from});
        int[] ox = {1, -1, 0, 0, 1, 1, -1, -1}, oz = {0, 0, 1, -1, 1, -1, 1, -1};
        int steps = 0;
        while (!open.isEmpty() && steps++ < 400_000) {
            int cur = (int) open.poll()[1];
            if (cur == dest) break;
            int cx = cur % N, cz = cur / N;
            for (int k = 0; k < 8; k++) {
                int nx = cx + ox[k], nz = cz + oz[k];
                if (nx < 0 || nz < 0 || nx >= N || nz >= N) continue;
                int n = nz * N + nx;
                if (cost[n] < 0) continue;
                float ng = g[cur] + cost[n] * (k < 4 ? 1f : 1.414f);
                if (ng >= g[n]) continue;
                g[n] = ng; prev[n] = cur;
                double h = Math.hypot(nx - dx0, nz - dz0);
                open.add(new long[]{(long) ((ng + h) * 1000), n});
            }
        }
        if (g[dest] == Float.MAX_VALUE) return new int[0];
        List<Integer> out = new ArrayList<>();
        for (int c = dest; c != from; c = prev[c]) out.add(c);
        out.add(from);
        int[] r = new int[out.size()];
        for (int i = 0; i < r.length; i++) r[i] = out.get(r.length - 1 - i);
        return r;
    }

    // ------------------------------------------------------------------ mouse (called by MouseHandlerMixin while open())

    private static void ensureCursor() {
        if (!Double.isNaN(curX)) return;
        curX = Minecraft.getInstance().getWindow().getGuiScaledWidth() / 2.0; curY = top() + size() / 2.0;
        zoom = 1; viewX = viewZ = N / 2.0;
    }

    public static void mouseMove(double dx, double dy) {
        Minecraft mc = Minecraft.getInstance();
        ensureCursor();
        double s = mc.getWindow().getGuiScale();
        curX += dx / s; curY += dy / s;
        curX = Math.max(0, Math.min(mc.getWindow().getGuiScaledWidth(), curX));
        curY = Math.max(0, Math.min(mc.getWindow().getGuiScaledHeight(), curY));
    }

    public static void scroll(double amount) {
        ensureCursor();
        double[] before = toMap(curX, curY);
        zoom = Math.max(1, Math.min(8, zoom * (amount > 0 ? 1.25 : 0.8)));
        double[] after = toMap(curX, curY);
        viewX += before[0] - after[0]; viewZ += before[1] - after[1];
        clampView();
    }

    public static void click(int button) {
        ensureCursor();
        if (button == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT) { destX = -1; path = new int[0]; return; }
        if (button != com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) return;
        double[] m = toMap(curX, curY);
        int x = (int) m[0], z = (int) m[1];
        if (x < 0 || z < 0 || x >= N || z >= N || cost[z * N + x] < 0) return;
        destX = x; destZ = z; lastDest = -1; ticks = 9;   // path on the next tick
    }

    // ------------------------------------------------------------------ drawing

    private static int size() {
        Minecraft mc = Minecraft.getInstance();
        return Math.min(mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight()) - 30;
    }
    private static int left() { return (Minecraft.getInstance().getWindow().getGuiScaledWidth() - size()) / 2; }
    private static int top() { return 15; }

    private static void clampView() {
        double half = N / zoom / 2;
        viewX = Math.max(half, Math.min(N - half, viewX));
        viewZ = Math.max(half, Math.min(N - half, viewZ));
    }

    private static double[] toMap(double sx, double sy) {
        double per = N / zoom / size();
        return new double[]{viewX + (sx - left() - size() / 2.0) * per, viewZ + (sy - top() - size() / 2.0) * per};
    }
    private static float[] toScreen(double mx, double mz) {
        double per = size() * zoom / N;
        return new float[]{(float) (left() + size() / 2.0 + (mx - viewX) * per), (float) (top() + size() / 2.0 + (mz - viewZ) * per)};
    }

    private static void drawBig(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        ensureCursor();
        int s = size(), l = left(), t = top();
        double half = N / zoom / 2;
        g.fill(l - 2, t - 2, l + s + 2, t + s + 2, 0xFF1A1A24);
        g.blit(TEX, l, t, l + s, t + s, (float) ((viewX - half) / N), (float) ((viewX + half) / N),
            (float) ((viewZ - half) / N), (float) ((viewZ + half) / N));
        g.enableScissor(l, t, l + s, t + s);
        int col = 0xFF000000 | Config.get().ravenguard.mapPathColor;
        int dot = Math.max(1, (int) Math.round(s * zoom / N));
        for (int i : path) {
            float[] p = toScreen(i % N + 0.5, i / N + 0.5);
            g.fill((int) p[0] - dot / 2, (int) p[1] - dot / 2, (int) p[0] - dot / 2 + dot, (int) p[1] - dot / 2 + dot, col);
        }
        if (destX >= 0) mark(g, toScreen(destX + 0.5, destZ + 0.5), 0xFFFFD700, 3);
        if (mc.player != null) mark(g, toScreen(mc.player.getX() + OFF, mc.player.getZ() + OFF), 0xFFFF3030, 2);
        g.disableScissor();
        // cursor
        int cx = (int) curX, cy = (int) curY;
        g.fill(cx - 4, cy, cx + 5, cy + 1, 0xFFFFFFFF);
        g.fill(cx, cy - 4, cx + 1, cy + 5, 0xFFFFFFFF);
        g.text(mc.font, "Click: go here   Right click: clear   Scroll: zoom", l, t + s + 4, 0xFFAAAAAA, true);
    }

    private static void mark(GuiGraphicsExtractor g, float[] p, int col, int r) {
        int x = (int) p[0], y = (int) p[1];
        g.fill(x - r - 1, y - r - 1, x + r + 2, y + r + 2, 0xFF000000);
        g.fill(x - r, y - r, x + r + 1, y + r + 1, col);
    }

    /** Small HUD map around you (1 pixel = 1 block), only while you have a destination. */
    private static int[] drawSmall(GuiGraphicsExtractor g, boolean preview) {
        Minecraft mc = Minecraft.getInstance();
        int s = 96;
        if (preview && (loaded == null || mc.player == null)) { g.fill(0, 0, s, s, 0x80303040); return new int[]{s, s}; }
        if (mc.player == null || loaded == null) return null;
        double px = mc.player.getX() + OFF, pz = mc.player.getZ() + OFF;
        float u0 = (float) ((px - s / 2.0) / N), v0 = (float) ((pz - s / 2.0) / N);
        g.fill(-1, -1, s + 1, s + 1, 0xFF1A1A24);
        g.enableScissor(0, 0, s, s);
        g.blit(TEX, 0, 0, s, s, u0, u0 + s / (float) N, v0, v0 + s / (float) N);
        int col = 0xFF000000 | Config.get().ravenguard.mapPathColor;
        for (int i : path) {
            int x = (int) Math.floor(i % N - px + s / 2.0), y = (int) Math.floor(i / N - pz + s / 2.0);
            if (x >= 0 && y >= 0 && x < s && y < s) g.fill(x, y, x + 1, y + 1, col);
        }
        if (destX >= 0) mark(g, new float[]{(float) (destX - px + s / 2.0), (float) (destZ - pz + s / 2.0)}, 0xFFFFD700, 1);
        mark(g, new float[]{s / 2f, s / 2f}, 0xFFFF3030, 1);
        g.disableScissor();
        return new int[]{s, s};
    }

    private static void renderWorld(net.minecraft.client.renderer.state.level.CameraRenderState camera, org.joml.Matrix4fc view) {
        Minecraft mc = Minecraft.getInstance();
        if (path.length < 2 || mc.player == null || !Config.get().ravenguard.mapWorldLine || !on()) return;
        Vec3 cam = camera.pos;
        var buffers = WorldRender.buffers();
        Matrix4f pose = new Matrix4f(view);
        VertexConsumer quads = buffers.getBuffer(RenderTypes.textSeeThrough(dev.meowguard.cosmetics.Cosmetics.white()));
        int c = Config.get().ravenguard.mapPathColor;
        float r = (c >> 16 & 255) / 255f, gg = (c >> 8 & 255) / 255f, b = (c & 255) / 255f;
        float y = (float) (mc.player.getY() + 0.15 - cam.y);
        int step = 3, prev = path[0];
        for (int k = step; k < path.length + step - 1; k += step) {
            int i = path[Math.min(k, path.length - 1)];
            double ax = prev % N - OFF + 0.5, az = prev / N - OFF + 0.5, bx = i % N - OFF + 0.5, bz = i / N - OFF + 0.5;
            if (Math.hypot(ax - cam.x, az - cam.z) < 64)
                SeeThroughBoxRenderer.beam(quads, pose, (float) (ax - cam.x), y, (float) (az - cam.z),
                    (float) (bx - cam.x), y, (float) (bz - cam.z), r, gg, b, 1f, 2f);
            prev = i;
        }
        buffers.endBatch();
    }
}
