package dev.meowgard.discord;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.meowgard.core.Chat;
import dev.meowgard.core.Config;
import dev.meowgard.core.Meow;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;

import java.io.Closeable;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Discord status: two lines you choose, a picture from your Discord application, and how long you've been on.
 *
 * <p>Talks only to the Discord app on your own computer, through its local pipe (the way every
 * game does). Nothing goes over the internet and nothing is sent to Hypixel. The name and pictures come from
 * the Discord application whose id is set (make one at discord.com/developers, upload pictures under Rich Presence).
 * Only shown while you're on Hypixel.
 */
public final class DiscordStatus {
    /** Meowtils' Discord app (it shows "Meowtils"): used when no own app id is set, like Meowtils does. */
    /** Kokito's own "Ravengard" app (pictures crypt / ruins / spawn), so it no longer clashes with Meowtils' app. */
    private static final String DEFAULT_APP = "1584440443804848254";
    public static final String[] LINES = {"NOTHING", "CUSTOM", "ITEM", "PLACE"};
    public static final String[] LINE_NAMES = {"Nothing", "Custom text", "Held item", "Where you are"};

    // What the game thread wants shown (null = nothing); the pipe thread sends it
    private static volatile String wantedJson = null;
    private static volatile boolean wantedClear = true;
    private static long sessionStart = System.currentTimeMillis() / 1000L;
    private static int tick = 0;
    private static volatile String lastError = "";
    private static volatile boolean connected = false;

    private DiscordStatus() {}

    public static String status() { return connected ? "connected" : lastError.isEmpty() ? "waiting for Discord" : lastError; }

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (++tick % 40 != 0) return;   // every 2 seconds
            build(mc);
        });
        Thread t = new Thread(DiscordStatus::loop, "meowgard-discord");
        t.setDaemon(true);
        t.start();
    }

    // ------------------------------------------------------------------ what to show (game thread)

    private static void build(Minecraft mc) {
        Config.Discord d = Config.get().discord;
        // only in Ravengard (town or dungeon): elsewhere on Hypixel Meowtils' own status shows
        if (!d.enabled || mc.player == null || !onHypixel(mc) || !dev.meowgard.ravengard.RunTracker.inRavengard()) {
            if (!wantedClear) sessionStart = System.currentTimeMillis() / 1000L;
            wantedClear = true;
            wantedJson = null;
            return;
        }
        if (wantedClear) sessionStart = System.currentTimeMillis() / 1000L;
        wantedClear = false;
        String details = line(mc, d.line1, d.line1Text);
        String state = line(mc, d.line2, d.line2Text);

        JsonObject activity = new JsonObject();
        activity.addProperty("type", 0);
        if (ok(details)) activity.addProperty("details", clip(details));
        if (ok(state)) activity.addProperty("state", clip(state));
        if (d.showTime) {
            JsonObject ts = new JsonObject();
            ts.addProperty("start", sessionStart);
            activity.add("timestamps", ts);
        }
        boolean builtIn = d.appId == null || d.appId.isBlank();
        if (builtIn || d.picture != null && !d.picture.isBlank()) {
            JsonObject assets = new JsonObject();
            // pictures by place: the built-in app has crypt / ruins / spawn; your own app: crypt / ruins / town
            assets.addProperty("large_image", builtIn ? (place() == null ? "spawn" : place())
                : d.placePictures ? (place() == null ? "town" : place()) : d.picture.trim());
            assets.addProperty("large_text", "Ravengard");
            activity.add("assets", assets);
        }
        wantedJson = activity.toString();
    }

    private static boolean ok(String s) { return s != null && s.trim().length() >= 2; }
    private static String clip(String s) { s = s.trim(); return s.length() > 128 ? s.substring(0, 127) + "…" : s; }

    /** On Hypixel (the server you joined is hypixel.net). */
    private static boolean onHypixel(Minecraft mc) {
        var server = mc.getCurrentServer();
        return server != null && server.ip != null && server.ip.toLowerCase(Locale.ROOT).contains("hypixel");
    }

    /** "crypt" / "ruins" in a dungeon, null in town. */
    private static String place() {
        return dev.meowgard.ravengard.RunTracker.inRun() ? dev.meowgard.ravengard.DungeonMap.loaded() : null;
    }

    private static String line(Minecraft mc, String kind, String custom) {
        return switch (kind == null ? "NOTHING" : kind) {
            case "CUSTOM" -> custom;
            case "PLACE" -> place() == null ? "In town" : "In the " + Character.toUpperCase(place().charAt(0)) + place().substring(1)
                + (dev.meowgard.ravengard.RunTracker.mode == null ? "" : " (" + dev.meowgard.ravengard.RunTracker.mode + ")");
            case "ITEM" -> {
                var stack = mc.player.getMainHandItem();
                yield stack.isEmpty() ? null : "Holding " + Chat.strip(stack.getHoverName().getString());
            }
            default -> null;
        };
    }

    // ------------------------------------------------------------------ the pipe (own thread)

    private static void loop() {
        Pipe pipe = null;
        String sent = null;
        long nextTry = 0, lastSend = 0;
        while (true) {
            try {
                Thread.sleep(1000);
                String want = wantedJson;
                if (want == null) {
                    if (pipe != null) {
                        try { setActivity(pipe, null); } catch (IOException ignored) {}
                        pipe.close();
                        pipe = null;
                        connected = false;
                        sent = null;
                    }
                    continue;
                }
                long now = System.currentTimeMillis();
                if (pipe == null) {
                    if (now < nextTry) continue;
                    nextTry = now + 15_000;
                    String appId = Config.get().discord.appId;
                    pipe = Pipe.open();
                    handshake(pipe, appId == null || appId.isBlank() ? DEFAULT_APP : appId.trim());
                    connected = true;
                    lastError = "";
                    sent = null;
                }
                // Send when it changes, and every 30s anyway so Discord doesn't drop it
                if (!want.equals(sent) || now - lastSend > 30_000) {
                    setActivity(pipe, want);
                    sent = want;
                    lastSend = now;
                }
            } catch (InterruptedException e) {
                return;
            } catch (Exception e) {
                lastError = e.getMessage() == null ? e.toString() : e.getMessage();
                connected = false;
                if (pipe != null) { pipe.close(); pipe = null; }
                Meow.LOG.debug("Meowgard: Discord status: {}", lastError);
            }
        }
    }

    private static void handshake(Pipe pipe, String appId) throws IOException {
        JsonObject hello = new JsonObject();
        hello.addProperty("v", 1);
        hello.addProperty("client_id", appId);
        pipe.write(0, hello.toString());
        Frame f = pipe.read();
        if (f.op != 1) throw new IOException("Discord answered the handshake with " + f.op);
        JsonObject o = JsonParser.parseString(f.body).getAsJsonObject();
        if (!"READY".equals(o.has("evt") ? o.get("evt").getAsString() : "")) throw new IOException("Discord said: " + f.body);
    }

    private static void setActivity(Pipe pipe, String activityJson) throws IOException {
        JsonObject args = new JsonObject();
        args.addProperty("pid", ProcessHandle.current().pid());
        if (activityJson != null) args.add("activity", JsonParser.parseString(activityJson));
        JsonObject cmd = new JsonObject();
        cmd.addProperty("cmd", "SET_ACTIVITY");
        cmd.add("args", args);
        cmd.addProperty("nonce", UUID.randomUUID().toString());
        pipe.write(1, cmd.toString());
        // read the answer (answering pings) so the pipe never fills up
        while (true) {
            Frame f = pipe.read();
            if (f.op == 3) { pipe.write(4, f.body); continue; }
            if (f.op == 2) throw new IOException("Discord closed the connection: " + f.body);
            return;
        }
    }

    private record Frame(int op, String body) {}

    /** Discord's local pipe: \\.\pipe\discord-ipc-N on Windows, a unix socket elsewhere. */
    private abstract static class Pipe implements Closeable {
        abstract void writeBytes(byte[] b) throws IOException;
        abstract void readFully(byte[] b) throws IOException;
        @Override public abstract void close();

        void write(int op, String json) throws IOException {
            byte[] body = json.getBytes(StandardCharsets.UTF_8);
            ByteBuffer buf = ByteBuffer.allocate(8 + body.length).order(ByteOrder.LITTLE_ENDIAN);
            buf.putInt(op).putInt(body.length).put(body);
            writeBytes(buf.array());
        }

        Frame read() throws IOException {
            byte[] head = new byte[8];
            readFully(head);
            ByteBuffer h = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN);
            int op = h.getInt(), len = h.getInt();
            if (len < 0 || len > 1 << 20) throw new IOException("bad frame from Discord");
            byte[] body = new byte[len];
            readFully(body);
            return new Frame(op, new String(body, StandardCharsets.UTF_8));
        }

        static Pipe open() throws IOException {
            boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
            if (windows) {
                for (int i = 0; i < 10; i++) {
                    try { return new WindowsPipe("\\\\.\\pipe\\discord-ipc-" + i); } catch (IOException ignored) {}
                }
                throw new IOException("Discord isn't running (no pipe found)");
            }
            List<String> bases = new ArrayList<>();
            for (String env : new String[]{"XDG_RUNTIME_DIR", "TMPDIR", "TMP", "TEMP"}) {
                String v = System.getenv(env);
                if (v != null && !v.isBlank()) bases.add(v);
            }
            bases.add("/tmp");
            for (String base : bases) {
                for (String sub : new String[]{"", "app/com.discordapp.Discord", "snap.discord", ".flatpak/com.discordapp.Discord/xdg-run"}) {
                    for (int i = 0; i < 10; i++) {
                        Path p = Path.of(base, sub, "discord-ipc-" + i);
                        if (!Files.exists(p)) continue;
                        try { return new UnixPipe(p); } catch (IOException ignored) {}
                    }
                }
            }
            throw new IOException("Discord isn't running (no socket found)");
        }
    }

    private static final class WindowsPipe extends Pipe {
        private final RandomAccessFile file;
        WindowsPipe(String path) throws IOException { file = new RandomAccessFile(path, "rw"); }
        @Override void writeBytes(byte[] b) throws IOException { file.write(b); }
        @Override void readFully(byte[] b) throws IOException { file.readFully(b); }
        @Override public void close() { try { file.close(); } catch (IOException ignored) {} }
    }

    private static final class UnixPipe extends Pipe {
        private final SocketChannel ch;
        UnixPipe(Path path) throws IOException {
            ch = SocketChannel.open(StandardProtocolFamily.UNIX);
            ch.connect(UnixDomainSocketAddress.of(path));
        }
        @Override void writeBytes(byte[] b) throws IOException {
            ByteBuffer buf = ByteBuffer.wrap(b);
            while (buf.hasRemaining()) ch.write(buf);
        }
        @Override void readFully(byte[] b) throws IOException {
            ByteBuffer buf = ByteBuffer.wrap(b);
            while (buf.hasRemaining()) if (ch.read(buf) < 0) throw new IOException("Discord closed the connection");
        }
        @Override public void close() { try { ch.close(); } catch (IOException ignored) {} }
    }
}
