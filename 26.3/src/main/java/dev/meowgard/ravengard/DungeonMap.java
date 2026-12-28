package dev.meowgard.ravengard;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.meowgard.core.Chat;
import dev.meowgard.core.Config;
import dev.meowgard.core.SeeThroughBoxRenderer;
import dev.meowgard.core.WorldRender;
import dev.meowgard.mixin.TabListAccess;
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
 * Clickable dungeon map. Ravengard's map picture (server pack tiles, 1 pixel = 1 block, map pixel = world + 256,
 * lined up from Kokito's /mg pos screenshots) is drawn by us while Tab is held in a dungeon; the mouse moves a cursor
 * instead of the camera, scroll zooms, left click picks a destination, right click clears it. The fastest path
 * (A* on the picture: light = floor, dark = wall but still allowed at a high cost because the picture has wrong walls)
 * shows on the big map, on our small map HUD and optionally as a line in the world. Reads only; sends nothing.
 */
public final class DungeonMap {
    private static final Identifier TEX = Identifier.fromNamespaceAndPath("meowgard", "rg_map");
    private static final int N = 512, OFF = 256;
    /** Map picture colours (from mooncake39's Ravenguard, MIT): walls, and the door edge/middle. */
    private static final java.util.Set<Integer> WALL = java.util.Set.of(0x434356, 0x38384B, 0x3D3D50), DOOR = java.util.Set.of(0xBD6600, 0xFFD83D, 0xFFCE47);
    private static String loaded;           // "crypt" / "ruins"
    private static float[] cost;            // per pixel, <0 = blocked
    private static int destX = -1, destZ = -1, lastFrom = -1, lastDest = -1;
    private static int[] path = new int[0]; // map pixel indices, player -> destination
    private static double curX = Double.NaN, curY, zoom = 1, viewX = N / 2.0, viewZ = N / 2.0;
    private static int ticks;

    public static void init() {
        HudElementRegistry.replaceElement(VanillaHudElements.PLAYER_LIST, old -> (g, delta) -> {
            if (shown()) drawBig(g); else old.extractRenderState(g, delta);
        });
        WorldRender.add(DungeonMap::line);
        dev.meowgard.core.Hud.add("rg_minimap", "Minimap", 4, 40, () -> dev.meowgard.core.Hud.editing && Config.get().ravengard.map || on() && loaded != null && (destX >= 0 || Config.get().ravengard.miniMap), DungeonMap::drawSmall);
    }

    static boolean on() { return Config.get().ravengard.map && RunTracker.inRun(); }

    /** Tab held in a dungeon with the map loaded, no menu open: our map shows (the camera still moves). */
    public static boolean shown() {
        Minecraft mc = Minecraft.getInstance();
        boolean o = on() && loaded != null && mc.gui.screen() == null && mc.options.keyPlayerList.isDown();
        if (!o) { curX = Double.NaN; cursorToggled = false; }
        return o;
    }

    private static boolean cursorToggled;

    /** The map is shown and the cursor key is held (or toggled on): the mouse moves our cursor, not the camera. */
    public static boolean open() {
        if (!shown()) return false;
        var rg = Config.get().ravengard;
        boolean o = rg.mapCursorToggle ? cursorToggled : dev.meowgard.core.Keys.isDown(rg.mapCursorKey);
        return o;
    }

    // ------------------------------------------------------------------ tick: which map, path

    public static void tick(Minecraft mc) {
        if (mc.player == null) return;
        if (shown() && Config.get().ravengard.mapCursorToggle && dev.meowgard.core.Keys.edge("map_cursor", Config.get().ravengard.mapCursorKey)) cursorToggled = !cursorToggled;
        if (++ticks % 4 == 0) trail(mc);
        if (ticks % 10 != 0) return;
        if (!on()) { if (loaded != null) { loaded = null; destX = -1; path = new int[0]; } portals = new int[0]; teammates = new int[0]; wall = warn = null; return; }
        readPortals(mc);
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
        if (dest != lastDest) { worldFailed = false; route(from, dest); }
        else if (from != lastFrom) {
            // still on the path: just cut off what's behind you (a full search every block made FPS drop)
            int on = -1;
            for (int k = 0; k < Math.min(path.length, 40) && on < 0; k++)
                if (Math.abs(path[k] % N - px) <= 1 && Math.abs(path[k] / N - pz) <= 1) on = k;
            if (on >= 0) { path = Arrays.copyOfRange(path, on, path.length); lastFrom = from; }
            else if (ticks - lastFind >= 10) route(from, dest);
        }
    }

    private static boolean worldFailed;
    private static int lastFind;

    private static void route(int from, int dest) {
        lastFind = ticks;
        int[] p = worldFailed ? new int[0] : find(from, dest, true);
        if (p.length == 0) { worldFailed = true; p = find(from, dest, false); }
        path = p; lastFrom = from; lastDest = dest;
    }

    /** Our minimap is on: Hypixel's is hidden (it's sidebar lines made of map glyphs, placed by their shader:
     *  background \ue100, frame \ue101, you \ue102, death wall \ue10e/\ue10f, tiles \ue110-\ue115 / \uf25d-\uf262). */
    public static boolean hidesHypixelMinimap() { return Config.get().ravengard.miniMap && Config.get().ravengard.map && RunTracker.inRun(); }

    public static boolean minimapLine(String s) {
        return s.chars().anyMatch(c -> c >= 0xE100 && c <= 0xE12B || c >= 0xF255 && c <= 0xF262);
    }

    /** For /mg pos: which map is loaded (null = none). */
    public static String loaded() { return loaded; }

    private static int cell(double v) { return Math.max(0, Math.min(N - 1, (int) Math.floor(v) + OFF)); }

    /** Gametest only. */
    public static String testForce;

    private static String which(Minecraft mc) {
        if (testForce != null) return testForce;
        Component h = ((TabListAccess) mc.gui.hud.getTabList()).meowgard$header();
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
                        if (mx >= 0 && mx < N && my >= 0 && my < N) img.setPixel(mx, my, t.getPixel(x, Math.max(1, Math.min(t.getHeight() - 2, y))));   // tiles' top/bottom rows are see-through: repeat the next row (no seam lines)
                    }
                }
            }
        } catch (Exception e) { img.close(); return; }
        loadArrow(mc);
        loadFrame(mc);
        loadPortals(mc);
        loadSkull(mc);
        // the picture's walls are wrong in 3 crypt spots (doors drawn as wall): add them, like any other door
        // (spots from mooncake39's Ravenguard, MIT, MapPicture.MissingDoor; only if still plain wall there)
        if (which.equals("crypt")) for (int[] d : new int[][]{{98, 223, 0}, {368, 278, 1}, {407, 255, 0}}) {
            int w = d[2] == 1 ? 4 : 3, h = d[2] == 1 ? 3 : 4;
            boolean wall = true;
            for (int y = d[1]; y < d[1] + h; y++) for (int x = d[0]; x < d[0] + w; x++) wall &= WALL.contains(img.getPixel(x, y) & 0xFFFFFF) && (img.getPixel(x, y) >>> 24) > 0;
            if (wall) for (int y = d[1]; y < d[1] + h; y++) for (int x = d[0]; x < d[0] + w; x++)
                img.setPixel(x, y, (d[2] == 1 ? y - d[1] : x - d[0]) == 1 ? 0xFFFFCE47 : 0xFFBD6600);
        }
        cost = new float[N * N];
        doorPx = new boolean[N * N];
        for (int i = 0; i < N * N; i++) {
            int c = img.getPixel(i % N, i / N), rgb = c & 0xFFFFFF;
            if ((c >>> 24) < 128) { cost[i] = -1; continue; }
            if (WALL.contains(rgb)) { cost[i] = 60; continue; }          // wall: only thin ledges inside rooms get crossed
            cost[i] = 1;                                                  // floor or door
            if (DOOR.contains(rgb)) for (int dz = -2; dz <= 2; dz++) for (int dx = -2; dx <= 2; dx++) {   // doors (+2 px): closed doors are solid in the world
                int x2 = i % N + dx, z2 = i / N + dz;
                if (x2 >= 0 && z2 >= 0 && x2 < N && z2 < N) doorPx[z2 * N + x2] = true;
            }
        }
        mc.getTextureManager().register(TEX, new DynamicTexture(() -> "meowgard map", img));
        loaded = which;
        destX = -1; path = new int[0];
    }

    // ------------------------------------------------------------------ A*

    /**
     * The map picture shows walls that aren't there and misses some that are, so near you (24 blocks, loaded chunks)
     * the real world decides: a spot is blocked if no height within 2 blocks of yours has room to stand (2 free blocks).
     */
    private static boolean[] doorPx = new boolean[0];
    private static byte[] world;   // 0 = not checked, 1 = free, 2 = blocked
    private static int worldY;

    private static boolean blockedInWorld(int n, int from, int dest) {
        if (n == from || n == dest || n < doorPx.length && doorPx[n]) return false;
        Minecraft mc = Minecraft.getInstance();
        int x = n % N - OFF, z = n / N - OFF;
        if (Math.abs(x - mc.player.getBlockX()) > 24 || Math.abs(z - mc.player.getBlockZ()) > 24) return false;
        if (world[n] != 0) return world[n] == 2;
        var level = mc.level;
        var pos = new net.minecraft.core.BlockPos.MutableBlockPos();
        if (!level.hasChunkAt(pos.set(x, worldY, z))) { world[n] = 1; return false; }
        boolean free = false;
        for (int y = worldY - 2; y <= worldY + 2 && !free; y++)
            free = level.getBlockState(pos.set(x, y, z)).getCollisionShape(level, pos).isEmpty()
                && level.getBlockState(pos.set(x, y + 1, z)).getCollisionShape(level, pos).isEmpty();
        world[n] = (byte) (free ? 1 : 2);
        return !free;
    }

    private static int[] find(int from, int dest, boolean useWorld) {
        if (useWorld) { world = new byte[N * N]; worldY = Minecraft.getInstance().player.getBlockY(); }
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
                if (cost[n] < 0 || useWorld && blockedInWorld(n, from, dest)) continue;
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
        if (x < 0 || z < 0 || x >= N || z >= N) return;
        if (cost[z * N + x] < 0) return;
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
        int col = 0xFF000000 | Config.get().ravengard.mapPathColor;
        int dot = Math.max(1, (int) Math.round(s * zoom / N));
        for (int i : path) {
            float[] p = toScreen(i % N + 0.5, i / N + 0.5);
            g.fill((int) p[0] - dot / 2, (int) p[1] - dot / 2, (int) p[0] - dot / 2 + dot, (int) p[1] - dot / 2 + dot, col);
        }
        drawWalls(g, l, t, l + s, t + s, (x, z) -> toScreen(x, z));
        float ps = (float) Math.max(0.25, s * zoom / N);
        for (int k = 0; k + 2 < portals.length; k += 3) portal(g, toScreen(portals[k] + 0.5, portals[k + 1] + 0.5), portals[k + 2], ps);
        if (!Double.isNaN(deathX)) skull(g, toScreen(deathX + OFF, deathZ + OFF), ps);
        BossSpots.draw(g, (x, z) -> toScreen(x + OFF, z + OFF), 1f);
        if (destX >= 0) star(g, toScreen(destX + 0.5, destZ + 0.5), 0xFFFFD700, 5);
        mates(g, (x, z) -> toScreen(x, z), (float) Math.max(0.5, Math.min(2, s * zoom / N)));
        if (mc.player != null) you(g, toScreen(mc.player.getX() + OFF, mc.player.getZ() + OFF), mc.player.getYRot(), (float) Math.max(0.5, Math.min(2, s * zoom / N)));
        g.disableScissor();
        // cursor
        if (open()) {
            ensureCursor();
            int cx = (int) curX, cy = (int) curY;
            g.fill(cx - 4, cy, cx + 5, cy + 1, 0xFFFFFFFF);
            g.fill(cx, cy - 4, cx + 1, cy + 5, 0xFFFFFFFF);
            g.text(mc.font, "Click: go here   Right click: clear   Scroll: zoom", l, t + s + 4, 0xFFAAAAAA, true);
        } else {
            var rg = Config.get().ravengard;
            g.text(mc.font, (rg.mapCursorToggle ? "Press " : "Hold ") + dev.meowgard.core.Keys.name(rg.mapCursorKey) + " for the cursor", l, t + s + 4, 0xFFAAAAAA, true);
        }
    }

    /** Hypixel's own player arrow (ui/minimap/player_marker.png from the server pack: only its arrow pixels, read when
     *  the map loads), pointing where you look. */
    private static int[] arrow; private static int arrowW, arrowH;

    /** Hypixel's minimap frame (ui/minimap/frame.png, 155x157, 4 yellow corner marks) and its see-through middle. */
    private static final Identifier FRAME = Identifier.fromNamespaceAndPath("meowgard", "rg_frame");
    private static boolean triedFrame;
    private static int frameW, frameH, inX, inY, inW, inH;

    private static void loadFrame(Minecraft mc) {
        frameW = 0;
        var res = mc.getResourceManager().getResource(Identifier.fromNamespaceAndPath("hypixel_ravengard", "textures/ui/minimap/frame.png"));
        if (res.isEmpty()) return;
        try (InputStream in = res.get().open()) {
            NativeImage t = NativeImage.read(in);
            int w = t.getWidth(), h = t.getHeight();
            for (int[] c : new int[][]{{0, 0}, {w - 1, 0}, {0, h - 1}, {w - 1, h - 1}}) t.setPixel(c[0], c[1], 0);
            int cx = w / 2, cy = h / 2, l = cx, r = cx, top = cy, bot = cy;
            while (l > 0 && (t.getPixel(l - 1, cy) >>> 24) == 0) l--;
            while (r < w - 1 && (t.getPixel(r + 1, cy) >>> 24) == 0) r++;
            while (top > 0 && (t.getPixel(cx + 20, top - 1) >>> 24) == 0) top--;
            while (bot < h - 1 && (t.getPixel(cx + 20, bot + 1) >>> 24) == 0) bot++;
            if (r - l < 20 || bot - top < 20) { t.close(); return; }
            inX = l; inY = top; inW = r - l + 1; inH = bot - top + 1;
            mc.getTextureManager().register(FRAME, new DynamicTexture(() -> "meowgard map frame", t));
            frameW = w; frameH = h;
        } catch (Exception ignored) {}
    }

    // ------------------------------------------------------------------ exit portals
    /** Exit portal circles: Hypixel puts them in the Tab header as glyph \ue104 (blue) / \ue105 (red), each coloured
     *  with its map position for their shader: x = R*2 + (G>>7), z = (G&127)*4 + (B>>6) (checked with your own
     *  marker \ue102 against /mg pos). Read only. Flat list x, z, red(0/1). */
    private static int[] portals = new int[0];
    /** Teammates from the Tab header: flat x, z, facing (0..63), kind (0 = teammate_marker, 1 = teammate_marker2). */
    private static int[] teammates = new int[0];
    static int[] teammates() { return teammates; }
    private static final int[][] mate = new int[2][]; private static final int[] mateW = new int[2], mateH = new int[2];
    private static final Identifier[] PORTAL = {Identifier.fromNamespaceAndPath("meowgard", "rg_portal_blue"), Identifier.fromNamespaceAndPath("meowgard", "rg_portal_red")};
    private static final int[] portalW = new int[2], portalH = new int[2];

    private static void readPortals(Minecraft mc) {
        Component h = ((TabListAccess) mc.gui.hud.getTabList()).meowgard$header();
        if (h == null) { portals = new int[0]; teammates = new int[0]; return; }
        List<Integer> out = new ArrayList<>(), mates = new ArrayList<>();
        h.visit((style, text) -> {
            var tc = style.getColor();
            if (tc == null) return java.util.Optional.empty();
            for (int i = 0; i < text.length(); i++) {
                char ch = text.charAt(i);
                int c = tc.getValue(), r = c >> 16 & 255, gr = c >> 8 & 255, b = c & 255;
                // teammates (\ue103 / \ue106, pack teammate_marker(2).png): same position code, low 6 bits of blue =
                // facing in 64ths of a turn (checked on your own marker \ue102 against your yaw in 6 dumps)
                if (ch == '\ue103' || ch == '\ue106') { mates.add(r * 2 + (gr >> 7)); mates.add((gr & 127) * 4 + (b >> 6)); mates.add(b & 63); mates.add(ch == '\ue106' ? 1 : 0); continue; }
                if (ch != '\ue104' && ch != '\ue105') continue;
                out.add(r * 2 + (gr >> 7)); out.add((gr & 127) * 4 + (b >> 6)); out.add(ch == '\ue105' ? 1 : 0);
            }
            return java.util.Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        int[] a = new int[out.size()];
        for (int i = 0; i < a.length; i++) a[i] = out.get(i);
        portals = a;
        int[] tm = new int[mates.size()];
        for (int i = 0; i < tm.length; i++) tm[i] = mates.get(i);
        teammates = tm;
        readWalls(h);
    }

    // ------------------------------------------------------------------ where you died
    private static double deathX = Double.NaN, deathZ;
    private static final Identifier SKULL = Identifier.fromNamespaceAndPath("meowgard", "rg_death");
    private static int skullW, skullH;

    /** Your death spot (world x/z) for the maps; NaN clears it (new run). */
    public static void died(double x, double z) { deathX = x; deathZ = z; }

    private static void loadSkull(Minecraft mc) {
        skullW = 0;
        var res = mc.getResourceManager().getResource(Identifier.fromNamespaceAndPath("hypixel_ravengard", "textures/ui/minimap/death_marker.png"));
        if (res.isEmpty()) return;
        try (InputStream in = res.get().open()) {
            NativeImage t = NativeImage.read(in);
            int w = t.getWidth(), hh = t.getHeight();
            for (int[] c : new int[][]{{0, 0}, {w - 1, 0}, {0, hh - 1}, {w - 1, hh - 1}})
                if (((t.getPixel(c[0], c[1]) >> 8) & 0xFFFF) == 0xFEFE) t.setPixel(c[0], c[1], 0);   // the pack's yellow corner marks
            mc.getTextureManager().register(SKULL, new DynamicTexture(() -> "meowgard death marker", t));
            skullW = w; skullH = hh;
        } catch (Exception ignored) {}
    }

    /** Hypixel's death marker (or a small white skull) at p, scale = screen px per map px (at least 1). */
    private static void skull(GuiGraphicsExtractor g, float[] p, float scale) {
        if (Double.isNaN(deathX)) return;
        float sc = Math.max(1, scale);
        g.pose().pushMatrix();
        g.pose().translate(p[0], p[1]);
        g.pose().scale(sc, sc);
        if (skullW > 0) g.blit(SKULL, -skullW / 2, -skullH / 2, skullW - skullW / 2, skullH - skullH / 2, 0, 1, 0, 1);
        else {
            String[] art = {".XXXXX.", "XXXXXXX", "X..X..X", "XXXXXXX", ".XX.XX.", ".X.X.X."};
            for (int y = 0; y < art.length; y++) for (int x = 0; x < 7; x++) {
                char c = art[y].charAt(x);
                g.fill(x - 3, y - 3, x - 2, y - 2, c == 'X' ? 0xFFF2F2F2 : 0xFF202020);
            }
        }
        g.pose().popMatrix();
    }

    // ------------------------------------------------------------------ death wall ("storm")
    /** The closing square: Tab header glyph \ue10f = wall now (red outside), \ue10e = where it goes next (white outline),
     *  each right after a supplementary glyph U+D0000+side (side length in map px). Centre from the colour V (24 bit):
     *  x = (V>>13) - 768, z = ((V>>1)&4095) - 768. Worked out from Kokito's 3 dumps + 2 screenshots (sizes 384/179
     *  and centres (223,261)/(142,293) matched). {x, z, side} or null. */
    private static int[] wall, warn;

    private static void readWalls(Component h) {
        int[][] found = new int[2][];
        int[] side = {0};
        h.visit((style, text) -> {
            var tc = style.getColor();
            for (int i = 0; i < text.length(); ) {
                int cp = text.codePointAt(i); i += Character.charCount(cp);
                if (cp >= 0xD0000 && cp <= 0xD0FFF) side[0] = cp - 0xD0000;
                else if ((cp == 0xE10E || cp == 0xE10F) && tc != null && side[0] > 0) {
                    int v = tc.getValue() & 0xFFFFFF;
                    found[cp == 0xE10F ? 0 : 1] = new int[]{(v >> 13) - 768, ((v >> 1) & 4095) - 768, side[0]};
                    side[0] = 0;
                }
            }
            return java.util.Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        wall = found[0]; warn = found[1];
    }

    /** Draws the wall on a map area (l,t)-(r,b) on screen; f maps map px -> screen. */
    private static void drawWalls(GuiGraphicsExtractor g, int l, int t, int r, int b, java.util.function.BiFunction<Double, Double, float[]> f) {
        if (wall != null) {
            float[] a = f.apply(wall[0] - wall[2] / 2.0, wall[1] - wall[2] / 2.0), c = f.apply(wall[0] + wall[2] / 2.0, wall[1] + wall[2] / 2.0);
            int x0 = Math.round(a[0]), y0 = Math.round(a[1]), x1 = Math.round(c[0]), y1 = Math.round(c[1]);
            int red = 0x70B02030;
            g.fill(l, t, r, Math.max(t, y0), red);
            g.fill(l, Math.min(b, y1), r, b, red);
            g.fill(l, Math.max(t, y0), Math.max(l, x0), Math.min(b, y1), red);
            g.fill(Math.min(r, x1), Math.max(t, y0), r, Math.min(b, y1), red);
            box(g, x0, y0, x1, y1, 0xFFC02030);
        }
        if (warn != null) {
            float[] a = f.apply(warn[0] - warn[2] / 2.0, warn[1] - warn[2] / 2.0), c = f.apply(warn[0] + warn[2] / 2.0, warn[1] + warn[2] / 2.0);
            box(g, Math.round(a[0]), Math.round(a[1]), Math.round(c[0]), Math.round(c[1]), 0xFFFFFFFF);
        }
    }

    private static void box(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int col) {
        g.fill(x0, y0, x1, y0 + 1, col); g.fill(x0, y1 - 1, x1, y1, col);
        g.fill(x0, y0, x0 + 1, y1, col); g.fill(x1 - 1, y0, x1, y1, col);
    }

    private static void loadPortals(Minecraft mc) {
        String[] names = {"portal_blue", "portal_red"};
        for (int k = 0; k < 2; k++) {
            portalW[k] = 0;
            var res = mc.getResourceManager().getResource(Identifier.fromNamespaceAndPath("hypixel_ravengard", "textures/ui/minimap/" + names[k] + ".png"));
            if (res.isEmpty()) continue;
            try (InputStream in = res.get().open()) {
                NativeImage t = NativeImage.read(in);
                int w = t.getWidth(), hh = t.getHeight();
                for (int[] c : new int[][]{{0, 0}, {w - 1, 0}, {0, hh - 1}, {w - 1, hh - 1}}) t.setPixel(c[0], c[1], 0);   // the pack's yellow corner marks
                mc.getTextureManager().register(PORTAL[k], new DynamicTexture(() -> "meowgard portal", t));
                portalW[k] = w; portalH[k] = hh;
            } catch (Exception ignored) {}
        }
    }

    /** A portal circle centred on p, scale = screen px per map px. Blue/red ring if the pack has no picture. */
    private static void portal(GuiGraphicsExtractor g, float[] p, int red, float scale) {
        int k = red == 1 ? 1 : 0;
        if (portalW[k] == 0) { mark(g, p, red == 1 ? 0xFFFF4040 : 0xFF40A0FF, Math.max(2, (int) (6 * scale))); return; }
        g.pose().pushMatrix();
        g.pose().translate(p[0], p[1]);
        g.pose().scale(scale, scale);
        g.blit(PORTAL[k], -portalW[k] / 2, -portalH[k] / 2, portalW[k] - portalW[k] / 2, portalH[k] - portalH[k] / 2, 0, 1, 0, 1);
        g.pose().popMatrix();
    }

    private static void loadArrow(Minecraft mc) {
        arrow = null;
        int[][] got = marker(mc, "player_marker");
        if (got != null) { arrow = got[0]; arrowW = got[1][0]; arrowH = got[1][1]; }
        for (int k = 0; k < 2; k++) {
            mate[k] = null;
            int[][] m = marker(mc, k == 0 ? "teammate_marker" : "teammate_marker2");
            if (m != null) { mate[k] = m[0]; mateW[k] = m[1][0]; mateH[k] = m[1][1]; }
        }
    }

    /** A marker picture from the pack without its yellow corner marks: {pixels, {w, h}}, or null. */
    private static int[][] marker(Minecraft mc, String name) {
        var res = mc.getResourceManager().getResource(Identifier.fromNamespaceAndPath("hypixel_ravengard", "textures/ui/minimap/" + name + ".png"));
        if (res.isEmpty()) return null;
        try (InputStream in = res.get().open(); NativeImage t = NativeImage.read(in)) {
            int x0 = 1 << 20, y0 = 1 << 20, x1 = -1, y1 = -1;
            for (int y = 0; y < t.getHeight(); y++) for (int x = 0; x < t.getWidth(); x++)   // skip the pack's 4 yellow corner marks
                if ((t.getPixel(x, y) >>> 24) > 0 && (t.getPixel(x, y) & 0xFFFFFF) != 0xFEFE06) { x0 = Math.min(x0, x); y0 = Math.min(y0, y); x1 = Math.max(x1, x); y1 = Math.max(y1, y); }
            if (x1 < 0) return null;
            int aw = x1 - x0 + 1, ah = y1 - y0 + 1;
            int[] a = new int[aw * ah];
            for (int y = 0; y < ah; y++) for (int x = 0; x < aw; x++) { int c = t.getPixel(x0 + x, y0 + y); a[y * aw + x] = (c & 0xFFFFFF) == 0xFEFE06 ? 0 : c; }
            return new int[][]{a, {aw, ah}};
        } catch (Exception ignored) { return null; }
    }

    private static void you(GuiGraphicsExtractor g, float[] p, float yaw, float scale) {
        if (arrow == null) { mark(g, p, 0xFFFF3030, scale > 1 ? 2 : 1); return; }
        pixels(g, p, yaw, scale, arrow, arrowW, arrowH);
    }

    private static void mates(GuiGraphicsExtractor g, java.util.function.BiFunction<Double, Double, float[]> at, float scale) {
        for (int k = 0; k + 3 < teammates.length; k += 4) {
            float[] p = at.apply(teammates[k] + 0.5, teammates[k + 1] + 0.5);
            int kind = teammates[k + 3];
            if (mate[kind] == null) { mark(g, p, 0xFF40C0FF, scale > 1 ? 2 : 1); continue; }
            pixels(g, p, teammates[k + 2] * 5.625f, scale, mate[kind], mateW[kind], mateH[kind]);
        }
    }

    private static void pixels(GuiGraphicsExtractor g, float[] p, float yaw, float scale, int[] arrow, int arrowW, int arrowH) {
        g.pose().pushMatrix();
        g.pose().translate(p[0], p[1]);
        g.pose().rotate((float) Math.toRadians(yaw + 180));
        g.pose().scale(scale, scale);
        g.pose().translate(-arrowW / 2f, -arrowH / 2f);
        for (int y = 0; y < arrowH; y++) for (int x = 0; x < arrowW; x++) {
            int c = arrow[y * arrowW + x];
            if ((c >>> 24) > 0) g.fill(x, y, x + 1, y + 1, c);
        }
        g.pose().popMatrix();
    }

    /** 5-point star (destination), black edge. */
    private static void star(GuiGraphicsExtractor g, float[] p, int col, int r) {
        int cx = Math.round(p[0]), cy = Math.round(p[1]);
        for (int pass = 0; pass < 2; pass++) {
            float R = pass == 0 ? r + 1.2f : r;
            int c = pass == 0 ? 0xFF000000 : col;
            for (int y = -r - 2; y <= r + 2; y++) for (int x = -r - 2; x <= r + 2; x++)
                if (inStar(x + 0.5f, y + 0.5f, R)) g.fill(cx + x, cy + y, cx + x + 1, cy + y + 1, c);
        }
    }

    private static boolean inStar(float x, float y, float R) {
        double a = Math.atan2(x, -y), seg = Math.PI * 2 / 5;
        double t = ((a % seg) + seg) % seg / seg;            // 0 = on a tip, 0.5 = between two tips
        double edge = R - (R - R * 0.42) * (1 - Math.abs(1 - 2 * t));
        return Math.hypot(x, y) <= edge;
    }

    private static void mark(GuiGraphicsExtractor g, float[] p, int col, int r) {
        int x = (int) p[0], y = (int) p[1];
        g.fill(x - r - 1, y - r - 1, x + r + 2, y + r + 2, 0xFF000000);
        g.fill(x - r, y - r, x + r + 1, y + r + 1, col);
    }

    /** Small HUD map like Hypixel's: its frame, 1 pixel per block (about 135 blocks across). */
    private static int[] drawSmall(GuiGraphicsExtractor g, boolean preview) {
        Minecraft mc = Minecraft.getInstance();
        if (preview && frameW == 0 && !triedFrame) { triedFrame = true; loadFrame(mc); }   // in the HUD editor outside a run
        boolean framed = frameW > 0;
        int w = framed ? inW : 96, h = framed ? inH : 96, ox = framed ? inX : 0, oy = framed ? inY : 0;
        int fw = framed ? frameW : 96, fh = framed ? frameH : 96;
        if (preview && (loaded == null || mc.player == null)) {
            if (framed) { g.fill(ox, oy, ox + w, oy + h, 0xFF1A1A24); g.blit(FRAME, 0, 0, fw, fh, 0, 1, 0, 1); }
            else g.fill(0, 0, fw, fh, 0x80303040);
            return new int[]{fw, fh};
        }
        if (mc.player == null || loaded == null) return null;
        double px = mc.player.getX() + OFF, pz = mc.player.getZ() + OFF;
        float u0 = (float) ((px - w / 2.0) / N), v0 = (float) ((pz - h / 2.0) / N);
        g.fill(ox - (framed ? 0 : 1), oy - (framed ? 0 : 1), ox + w + (framed ? 0 : 1), oy + h + (framed ? 0 : 1), 0xFF1A1A24);
        g.enableScissor(ox, oy, ox + w, oy + h);
        g.blit(TEX, ox, oy, ox + w, oy + h, u0, u0 + w / (float) N, v0, v0 + h / (float) N);
        int col = 0xFF000000 | Config.get().ravengard.mapPathColor;
        for (int i : path) {
            int x = (int) Math.floor(i % N - px + w / 2.0), y = (int) Math.floor(i / N - pz + h / 2.0);
            if (x >= 0 && y >= 0 && x < w && y < h) g.fill(ox + x, oy + y, ox + x + 1, oy + y + 1, col);
        }
        drawWalls(g, ox, oy, ox + w, oy + h, (x, z) -> new float[]{(float) (ox + x - px + w / 2.0), (float) (oy + z - pz + h / 2.0)});
        for (int k = 0; k + 2 < portals.length; k += 3)
            portal(g, new float[]{(float) (ox + portals[k] + 0.5 - px + w / 2.0), (float) (oy + portals[k + 1] + 0.5 - pz + h / 2.0)}, portals[k + 2], 1f);
        if (!Double.isNaN(deathX)) skull(g, new float[]{(float) (ox + deathX + OFF - px + w / 2.0), (float) (oy + deathZ + OFF - pz + h / 2.0)}, 1f);
        BossSpots.draw(g, (x, z) -> new float[]{(float) (ox + x + OFF - px + w / 2.0), (float) (oy + z + OFF - pz + h / 2.0)}, 0.5f);
        if (destX >= 0) star(g, new float[]{(float) (ox + destX - px + w / 2.0), (float) (oy + destZ - pz + h / 2.0)}, 0xFFFFD700, 3);
        mates(g, (x, z) -> new float[]{(float) (ox + x - px + w / 2.0), (float) (oy + z - pz + h / 2.0)}, 1f);
        you(g, new float[]{ox + w / 2f, oy + h / 2f}, mc.player.getYRot(), 1f);
        g.disableScissor();
        if (framed) g.blit(FRAME, 0, 0, fw, fh, 0, 1, 0, 1);
        return new int[]{fw, fh};
    }

    /** World trail: a few dust particles (client-side only, nothing sent) along the next 32 blocks of the path, every
     *  2 blocks, drifting toward the destination. The path is smoothed so it doesn't zigzag. */
    private static void trail(Minecraft mc) {
        var rg = Config.get().ravengard;
        if (path.length < 2 || mc.level == null || !rg.mapWorldLine || rg.mapTrail >= 2 || !on()) return;
        // soft dust that fades from your path colour to a lighter shade; "fewer" = every 4 blocks instead of 1.5
        int c = rg.mapPathColor & 0xFFFFFF, light = mixWhite(c, 0.55f);
        // "Clouds" (0): big soft puffs close together; "Dust" (1): the small dust he liked as the light option
        var dust = new net.minecraft.core.particles.DustColorTransitionOptions(c, light, rg.mapTrail == 1 ? 0.8f : 2.6f);
        double y = mc.player.getY() + (rg.mapTrail == 1 ? 0.3 : 0.5), gap = rg.mapTrail == 1 ? 1.5 : 1.1, phase = (ticks / 4 % 3) * gap / 3, walked = 0, next = phase;
        double[] prev = smooth(0);
        for (int k = 1; k < path.length && walked < 32; k++) {
            double[] cur = smooth(k);
            double d = Math.hypot(cur[0] - prev[0], cur[1] - prev[1]);
            while (next <= walked + d && d > 0) {
                double f = (next - walked) / d;
                mc.level.addAlwaysVisibleParticle(dust, true, prev[0] + (cur[0] - prev[0]) * f, y, prev[1] + (cur[1] - prev[1]) * f, 0, 0, 0);
                next += gap;
            }
            walked += d;
            prev = cur;
        }
    }

    private static int mixWhite(int c, float f) {
        int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
        return (int) (r + (255 - r) * f) << 16 | (int) (g + (255 - g) * f) << 8 | (int) (b + (255 - b) * f);
    }

    /** Trail style "Line": a thin line along the next 32 blocks of the path, 0.2 above your feet' height. */
    private static void line(net.minecraft.client.renderer.state.level.CameraRenderState camera, org.joml.Matrix4fc view) {
        Minecraft mc = Minecraft.getInstance();
        var rg = Config.get().ravengard;
        if (path.length < 2 || mc.player == null || !rg.mapWorldLine || rg.mapTrail != 2 || !on()) return;
        Vec3 cam = camera.pos;
        var buffers = WorldRender.buffers();
        Matrix4f pose = new Matrix4f(view);
        VertexConsumer quads = buffers.getBuffer(RenderTypes.text(dev.meowgard.cosmetics.Cosmetics.white()));
        int c = rg.mapPathColor;
        float r = (c >> 16 & 255) / 255f, g = (c >> 8 & 255) / 255f, b = (c & 255) / 255f;
        float y = (float) (mc.player.getY() + 0.2 - cam.y);
        double[] prev = smooth(0);
        double walked = 0;
        for (int k = 1; k < path.length && walked < 32; k++) {
            double[] cur = smooth(k);
            walked += Math.hypot(cur[0] - prev[0], cur[1] - prev[1]);
            SeeThroughBoxRenderer.beam(quads, pose, (float) (prev[0] - cam.x), y, (float) (prev[1] - cam.z),
                (float) (cur[0] - cam.x), y, (float) (cur[1] - cam.z), r, g, b, 0.9f, 0.6f);
            prev = cur;
        }
        buffers.endBatch();
    }

    /** Path point k in world x/z, averaged with its neighbours (3 points: 5 cut corners through walls). */
    private static double[] smooth(int k) {
        double x = 0, z = 0; int n = 0;
        for (int i = Math.max(0, k - 1); i <= Math.min(path.length - 1, k + 1); i++) { x += path[i] % N; z += path[i] / N; n++; }
        return new double[]{x / n - OFF + 0.5, z / n - OFF + 0.5};
    }
}
