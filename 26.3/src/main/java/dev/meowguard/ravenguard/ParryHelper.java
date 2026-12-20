package dev.meowguard.ravenguard;

import dev.meowguard.core.Chat;
import dev.meowguard.core.Config;
import dev.meowguard.core.Hud;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Parry Helper that learns. Every sound a mob makes near you is a possible attack cue ("mob|sound"). When a hit lands
 * on you (Ravenguard plays feature.combat.parry / block / unblockable at you, or you just get hurt), every cue from
 * 0.15-2.5 s before gets the hit and its delay. A cue that is followed by a hit most of the time is an attack; if its
 * hits are mostly "unblockable" (you blocked/parried and still took it) it's a heavy. Once learned, the cue shows
 * PARRY (or HEAVY) with a bar that runs out when you should press, minus your ping. Learned moves are saved in
 * config/meowguard/parry.json; every cue, hit and warning also goes to config/meowguard/parry-log.txt (for Kokito to
 * check friends' fights). Reads sounds only; sends nothing.
 */
public final class ParryHelper {
    public static final class Move {
        public int seen, hits, normal, heavy;
        public double delay;   // average ms from cue to hit
        boolean attack() { return hits >= 3 && hits >= seen * 0.5; }
        boolean isHeavy() { return heavy >= 2 && heavy > normal; }
    }

    private record Cue(long t, String key) {}
    private static Map<String, Move> moves = new HashMap<>();
    private static final List<Cue> recent = new ArrayList<>();
    private static final Map<String, Long> lastSeen = new HashMap<>();
    private static long outcomeAt = 0; private static int outcome = -1;   // 0 hurt, 1 block, 2 parry, 3 heavy
    private static String warnKey; private static long warnStart, warnHit; private static boolean warnHeavy;
    private static boolean dirty, loaded;

    private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("meowguard").resolve("parry.json"); }

    public static void init() {
        Hud.Element e = Hud.add("rg_parry", "Parry Helper", 190, 150, () -> Config.get().ravenguard.parryHelper, ParryHelper::draw);
        e.centered = true;
    }

    private static boolean on() { return Config.get().ravenguard.parryHelper && RunTracker.inRun(); }

    public static void onSound(String id, double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !on()) return;
        load();
        long now = System.currentTimeMillis();
        Vec3 at = new Vec3(x, y, z);
        double dist = Math.sqrt(mc.player.distanceToSqr(at));
        int kind = id.endsWith("feature.combat.unblockable") ? 3 : id.endsWith("feature.combat.parry") ? 2
            : id.endsWith("feature.combat.block") ? 1 : id.equals("minecraft:entity.player.hurt") ? 0 : -1;
        if (kind >= 0 && dist < 3) {
            log("HIT " + id.replaceFirst("^[a-z_]+:", ""));
            if (outcome < 0) outcomeAt = now;
            outcome = Math.max(outcome, kind);
            return;
        }
        if (dist > 12 || id.contains("step") || id.contains("ambient") || id.contains(".hurt") || id.contains("death")
            || id.contains("player.") || id.contains("combat") || id.contains("regen") || id.contains("ambience") || id.contains("music")) return;
        String mob = mobNear(mc, at);
        if (mob == null) return;
        String key = mob + "|" + id;
        Long last = lastSeen.put(key, now);
        if (last != null && now - last < 300) return;
        moves.computeIfAbsent(key, k -> new Move()).seen++;
        recent.add(new Cue(now, key));
        Move m = moves.get(key);
        log(String.format(java.util.Locale.ROOT, "CUE %s %.1fm", key, dist));
        if (m.attack()) {
            warnKey = key; warnStart = now; warnHit = now + (long) m.delay; warnHeavy = m.isHeavy();
            log("WARN " + (warnHeavy ? "HEAVY " : "PARRY ") + key + " hit in " + Math.round(m.delay) + " ms, ping " + ping(mc));
        }
        dirty = true;
    }

    public static void tick(Minecraft mc) {
        long now = System.currentTimeMillis();
        if (outcome >= 0 && now - outcomeAt > 150) {
            log("RESULT " + new String[]{"hurt", "block", "parry", "heavy"}[outcome]);
            for (Iterator<Cue> it = recent.iterator(); it.hasNext(); ) {
                Cue c = it.next();
                long d = outcomeAt - c.t;
                if (d < 150 || d > 2500) continue;
                Move m = moves.get(c.key);
                m.delay = m.hits == 0 ? d : (m.delay * Math.min(m.hits, 9) + d) / (Math.min(m.hits, 9) + 1);
                m.hits++;
                if (outcome == 3) m.heavy++; else if (outcome >= 1) m.normal++;
                it.remove();
            }
            outcome = -1;
            dirty = true;
        }
        recent.removeIf(c -> now - c.t > 3000);
        if (warnKey != null && now > warnHit + 400) warnKey = null;
        if (dirty && mc.player != null && mc.player.tickCount % 200 == 0) save();
    }

    private static String mobNear(Minecraft mc, Vec3 at) {
        for (Entity e : mc.level.getEntities((Entity) null, new AABB(at, at).inflate(2), x -> x instanceof Display.ItemDisplay)) {
            String m = LootHighlight.modelOf(e);
            if (m == null) continue;
            int i = m.indexOf(":entity/");
            if (i < 0) continue;
            int j = m.indexOf('/', i + 8);
            return j < 0 ? m.substring(i + 8) : m.substring(i + 8, j);
        }
        return null;
    }

    private static int ping(Minecraft mc) {
        var info = mc.getConnection() == null || mc.player == null ? null : mc.getConnection().getPlayerInfo(mc.player.getUUID());
        return info == null ? 0 : info.getLatency();
    }

    private static int[] draw(GuiGraphicsExtractor g, boolean preview) {
        Minecraft mc = Minecraft.getInstance();
        boolean heavy; float left;
        if (preview && warnKey == null) { heavy = false; left = 0.5f; }
        else {
            if (warnKey == null) return null;
            long now = System.currentTimeMillis();
            long pressAt = warnHit - ping(mc) - Config.get().ravenguard.parryEarlyMs;
            left = Math.max(0, Math.min(1, (pressAt - now) / (float) Math.max(1, pressAt - warnStart)));
            heavy = warnHeavy;
        }
        String text = heavy ? "HEAVY" : left <= 0 ? "PARRY NOW" : "PARRY";
        int col = heavy ? 0xFFC060FF : left <= 0 ? 0xFF55FF55 : 0xFFFFFFFF;
        int w = 60;
        int tw = mc.font.width(text);
        g.text(mc.font, text, (w - tw) / 2, 0, col, true);
        g.fill(0, 11, w, 14, 0xA0000000);
        g.fill(0, 11, Math.round(w * left), 14, col);
        return new int[]{w, 14};
    }

    private static final java.time.format.DateTimeFormatter TIME = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");

    /** One line in parry-log.txt (stops at 5 MB so it can't fill the disk). */
    private static void log(String line) {
        try {
            Path f = file().resolveSibling("parry-log.txt");
            if (Files.exists(f) && Files.size(f) > 5_000_000) return;
            Files.createDirectories(f.getParent());
            Files.writeString(f, java.time.LocalDateTime.now().format(TIME) + " " + line + "\n",
                java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
        } catch (Exception ignored) {}
    }

    // ------------------------------------------------------------------ save / list

    private static void load() {
        if (loaded) return;
        loaded = true;
        try {
            if (Files.exists(file())) {
                Map<String, Move> m = Config.GSON_PUBLIC.fromJson(Files.readString(file()),
                    new com.google.gson.reflect.TypeToken<Map<String, Move>>() {}.getType());
                if (m != null) moves = m;
            }
        } catch (Exception ignored) {}
    }

    private static void save() {
        dirty = false;
        try { Files.createDirectories(file().getParent()); Files.writeString(file(), Config.GSON_PUBLIC.toJson(moves)); } catch (Exception ignored) {}
    }

    public static void list() {
        load();
        int n = 0;
        for (var e : moves.entrySet()) {
            Move m = e.getValue();
            if (!m.attack()) continue;
            n++;
            String[] k = e.getKey().split("\\|", 2);
            Chat.info(k[0].replace('_', ' ') + ": " + k[1].replaceFirst("^[a-z_]+:", "") + (m.isHeavy() ? " HEAVY" : "")
                + " (" + m.hits + " hits, " + Math.round(m.delay) + " ms)");
        }
        if (n == 0) Chat.info("No attacks learned yet. Play a dungeon with the Parry Helper on.");
    }

    public static void reset() {
        moves = new HashMap<>(); recent.clear(); warnKey = null; loaded = true; save();
        Chat.info("Parry Helper forgot everything it learned.");
    }
}
