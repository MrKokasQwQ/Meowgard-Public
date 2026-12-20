package dev.meowguard.spotify;

import com.mojang.blaze3d.platform.NativeImage;
import dev.meowguard.core.Config;
import dev.meowguard.core.Hud;
import dev.meowguard.core.Keys;
import dev.meowguard.core.Meow;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * What Spotify is playing, read from Windows' own media controls the way zk does it (no Spicetify, nothing to
 * link): one hidden PowerShell process for the whole game (spotify-bridge.ps1) prints a line a second, and the
 * keys hand it prev / next / toggle through a small file. Nothing goes over the network.
 */
public final class SpotifyHud {
    private static final Identifier ART = Identifier.fromNamespaceAndPath("meowguard", "spotify_art");
    private static final int W = 190, H = 42;

    private static volatile String title = "", artist = "", status = "";
    private static volatile long posMs, durMs, updatedAt, receivedAt;
    private static volatile boolean none = true;
    private static volatile long noneSince = 0;
    private static volatile int[] pendingPixels = null;
    private static volatile int artSeq = -1;
    private static volatile int artHash = 0;
    private static boolean hasArt = false;
    private static DynamicTexture texture = null;
    private static long pausedSince = 0;

    private static Process process;
    private static long nextStartAttempt = 0;

    private SpotifyHud() {}

    /** Windows' media controls only exist on Windows. */
    public static boolean windows() { return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win"); }

    public static boolean supported() { return windows(); }

    public static void init() {
        Hud.Element e = Hud.add("spotify", "Spotify", 354, 400, () -> Config.get().spotify.enabled && supported(), SpotifyHud::draw);
        e.anywhere = true;
        Runtime.getRuntime().addShutdownHook(new Thread(SpotifyHud::stop, "meowguard-spotify-stop"));
    }

    public static void tick() {
        Config.Spotify c = Config.get().spotify;
        if (!c.enabled || !windows()) { stop(); return; }
        long now = System.currentTimeMillis();
        if (process != null && process.isAlive() && receivedAt > 0 && now - receivedAt > 20_000) stop();   // stuck: start it again
        if (process == null || !process.isAlive()) start();
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() == null && mc.player != null) {
            if (Keys.comboPressed(c.prev)) send("prev");
            if (Keys.comboPressed(c.toggle)) send("toggle");
            if (Keys.comboPressed(c.next)) send("next");
        }
        int[] px = pendingPixels;
        if (px != null) { pendingPixels = null; uploadPixels(px); }
    }

    private static Path file(String name) { return Config.DIR.resolve(name).toAbsolutePath(); }

    private static void start() {
        long now = System.currentTimeMillis();
        if (now < nextStartAttempt) return;
        nextStartAttempt = now + 10_000;
        try {
            Path script = file("spotify-bridge.ps1");
            try (InputStream in = SpotifyHud.class.getResourceAsStream("/assets/meowguard/spotify-bridge.ps1")) {
                if (in == null) return;
                Files.write(script, in.readAllBytes());
            }
            Files.deleteIfExists(file("spotify-cmd.txt"));
            ProcessBuilder pb = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass",
                "-WindowStyle", "Hidden", "-File", script.toString(),
                "-Parent", String.valueOf(ProcessHandle.current().pid()), "-Art", file("spotify-art.bin").toString(), "-Cmd", file("spotify-cmd.txt").toString());
            pb.redirectErrorStream(true);
            Process p = pb.start();
            p.getOutputStream().close();   // it never reads what we type
            process = p;
            receivedAt = now;
            Thread reader = new Thread(() -> read(p), "meowguard-spotify");
            reader.setDaemon(true);
            reader.start();
        } catch (Exception ex) {
            Meow.LOG.warn("Meowguard: Spotify bridge could not start: {}", ex.toString());
            process = null;
        }
    }

    private static void read(Process p) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) accept(line.trim());
        } catch (Exception ignored) {}
    }

    /** One line from the bridge: "NONE", or status, title, artist, position (s), length (s), cover number. */
    static void accept(String line) {
        long now = System.currentTimeMillis();
        if (line.equals("NONE")) { if (noneSince == 0) noneSince = now; receivedAt = now; return; }
        String[] p = line.split("\u001f", -1);
        if (p.length < 6) return;   // a PowerShell error line, not ours
        noneSince = 0;
        none = false;
        status = p[0];
        title = p[1].isBlank() ? "Spotify" : p[1];
        artist = p[2];
        posMs = seconds(p[3]);
        durMs = seconds(p[4]);
        updatedAt = now;
        receivedAt = now;
        int seq;
        try { seq = Integer.parseInt(p[5].trim()); } catch (NumberFormatException e) { seq = artSeq; }
        if (seq != artSeq) { artSeq = seq; loadArt(); }
    }

    private static long seconds(String s) {
        try { return Math.round(Double.parseDouble(s.trim()) * 1000); } catch (NumberFormatException e) { return 0; }
    }

    /** The cover the bridge just wrote (a JPEG or PNG), decoded here on the reader thread. */
    private static void loadArt() {
        try {
            byte[] bytes = Files.readAllBytes(file("spotify-art.bin"));
            if (bytes.length < 32 || bytes.length > 2_000_000) return;
            int hash = java.util.Arrays.hashCode(bytes);
            if (hash == artHash) return;
            int[] px = decode64(bytes);
            if (px != null) { artHash = hash; pendingPixels = px; }
        } catch (Exception ignored) {}
    }

    /**
     * A JPEG or PNG to 64x64 ARGB with stb_image (what Minecraft itself decodes images with). Deliberately not
     * javax.imageio: that starts Java's desktop toolkit, which on Windows can mess with keyboard focus (alt-tab).
     */
    static int[] decode64(byte[] bytes) {
        java.nio.ByteBuffer buf = org.lwjgl.system.MemoryUtil.memAlloc(bytes.length);
        try (org.lwjgl.system.MemoryStack st = org.lwjgl.system.MemoryStack.stackPush()) {
            buf.put(bytes).flip();
            java.nio.IntBuffer w = st.mallocInt(1), h = st.mallocInt(1), comp = st.mallocInt(1);
            java.nio.ByteBuffer img = org.lwjgl.stb.STBImage.stbi_load_from_memory(buf, w, h, comp, 4);
            if (img == null) return null;
            int iw = w.get(0), ih = h.get(0);
            int[] px = new int[64 * 64];
            for (int y = 0; y < 64; y++)
                for (int x = 0; x < 64; x++) {
                    int i = ((y * ih / 64) * iw + (x * iw / 64)) * 4;
                    px[y * 64 + x] = 0xFF000000 | (img.get(i) & 0xFF) << 16 | (img.get(i + 1) & 0xFF) << 8 | (img.get(i + 2) & 0xFF);
                }
            org.lwjgl.stb.STBImage.stbi_image_free(img);
            return px;
        } finally {
            org.lwjgl.system.MemoryUtil.memFree(buf);
        }
    }

    /** prev / next / toggle: written to a file the bridge looks for five times a second. */
    private static void send(String cmd) {
        if (process == null || !process.isAlive()) return;
        try {
            Path tmp = file("spotify-cmd.tmp");
            Files.writeString(tmp, cmd, StandardCharsets.UTF_8);
            Files.move(tmp, file("spotify-cmd.txt"), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        } catch (Exception ignored) {}
    }

    public static void stop() {
        if (process != null) {
            process.destroy();
            process = null;
        }
    }

    /** Render thread: a 64x64 ARGB cover into the texture. */
    private static void uploadPixels(int[] px) {
        try {
            if (texture == null) {
                texture = new DynamicTexture(() -> "Meowguard Spotify art", 64, 64, true);
                Minecraft.getInstance().getTextureManager().register(ART, texture);
            }
            NativeImage dst = texture.getPixels();
            if (dst == null) return;
            for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) dst.setPixel(x, y, px[y * 64 + x]);
            texture.upload();
            hasArt = true;
        } catch (Exception e) {
            hasArt = false;
        }
    }

    private static boolean playing() { return "Playing".equalsIgnoreCase(status) || "4".equals(status); }

    private static String time(long ms) {
        long s = Math.max(0, ms / 1000);
        return (s / 60) + ":" + String.format("%02d", s % 60);
    }

    private static int[] draw(GuiGraphicsExtractor g, boolean preview) {
        Config.Spotify c = Config.get().spotify;
        String t = title, a = artist;
        long pos = posMs, dur = durMs;
        boolean play = playing();
        boolean hide = false;
        {
            if (none || t.isEmpty()) hide = true;
            long now = System.currentTimeMillis();
            if (play) { pausedSince = 0; pos = pos + Math.max(0, now - updatedAt); if (dur > 0) pos = Math.min(dur, pos); }
            else {
                if (pausedSince == 0) pausedSince = now;
                if (c.hideWhenPausedSec > 0 && now - pausedSince > c.hideWhenPausedSec * 1000L) hide = true;
            }
            if (noneSince != 0 && now - noneSince > 4000) hide = true;   // Spotify really closed
            if (now - receivedAt > 20000) hide = true;   // bridge gone quiet
        }
        // nothing playing: hidden, but the HUD editor still shows the full-size sample to move it by
        if (hide) {
            if (!preview) return null;
            t = "Song title"; a = "Artist"; pos = 61_000; dur = 168_000; play = true;
        }
        Font font = Minecraft.getInstance().font;
        if (c.background != 1) dev.meowguard.gui.Theme.panel(g, 0, 0, W, H);
        int textX = 8;
        if (hasArt && !preview) { g.blit(RenderPipelines.GUI_TEXTURED, ART, 7, 5, 0f, 0f, 32, 32, 64, 64, 64, 64); textX = 45; }
        else if (preview) { g.fill(7, 5, 39, 37, 0xFF3A2E5E); textX = 45; }
        int textW = W - textX - 6;
        String shownTitle = trim(font, "§l" + t, textW).substring(2);
        String clock = dur > 0 ? time(pos) + " / " + time(dur) : time(pos);
        String shownArtist = trim(font, a, textW - font.width(clock) - 8);   // never runs into the time
        int tx = switch (c.textAlign) { case 1 -> textX + (textW - font.width(shownTitle)) / 2; case 2 -> textX + textW - font.width(shownTitle); default -> textX; };
        g.text(font, "§l" + shownTitle, tx, 7, dev.meowguard.gui.Theme.TITLE, true);
        g.text(font, shownArtist, textX, 18, dev.meowguard.gui.Theme.ACCENT, true);
        g.text(font, clock, W - 6 - font.width(clock), 18, dev.meowguard.gui.Theme.DIM, true);
        int barY = 31, barX = textX, barW = W - textX - 6;
        g.fill(barX, barY, barX + barW, barY + 2, dev.meowguard.gui.Theme.TRACK);
        int filled = dur > 0 ? (int) (barW * Math.min(1.0, (double) pos / dur)) : 0;
        g.fill(barX, barY, barX + filled, barY + 2, play ? dev.meowguard.gui.Theme.ACCENT : dev.meowguard.gui.Theme.FAINT);
        return new int[]{W, H};
    }

    private static String trim(Font font, String s, int max) {
        if (font.width(s) <= max) return s;
        while (s.length() > 1 && font.width(s + "...") > max) s = s.substring(0, s.length() - 1);
        return s + "...";
    }
}
