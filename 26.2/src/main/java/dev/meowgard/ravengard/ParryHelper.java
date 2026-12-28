package dev.meowgard.ravengard;

import dev.meowgard.core.Chat;
import dev.meowgard.core.Config;
import dev.meowgard.core.Hud;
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
 * on you (Ravengard plays feature.combat.parry / block / unblockable at you, or you just get hurt), every cue from
 * 0.15-2.5 s before gets the hit and its delay. A cue that is followed by a hit most of the time is an attack; if its
 * hits are mostly "unblockable" (you blocked/parried and still took it) it's a heavy. Once learned, the cue shows
 * PARRY (or HEAVY) with a bar that runs out when you should press, minus your ping. Learned moves are saved in
 * config/meowgard/parry.json; every cue, hit and warning also goes to config/meowgard/parry-log.txt (for Kokito to
 * check friends' fights). Reads sounds only; sends nothing.
 */
public final class ParryHelper {
    public static final class Move {
        public int seen, hits, normal, heavy;
        public double delay;   // average ms from cue to hit
        public int vn; public double sum, sumSq;   // every cue->hit delay, for how steady it is
        double spread() { return vn == 0 ? 1e9 : Math.sqrt(Math.max(0, sumSq / vn - (sum / vn) * (sum / vn))); }
        /** An attack: followed by a hit most times (60%+), 4+ times, always about the same time later (spread under
         *  200 ms). Looping animations (a goblin aiming) come before hits too, but at random delays. */
        boolean attack() { return vn >= 4 && hits >= seen * 0.6 && spread() < 200; }
        boolean isHeavy() { return heavy >= 2 && heavy > normal; }
    }

    private static final long GUESS_MS = 700;
    private record Cue(long t, String key) {}
    private static Map<String, Move> moves = new HashMap<>();
    private static final List<Cue> recent = new ArrayList<>();
    private static final Map<String, Long> lastSeen = new HashMap<>();
    private static long outcomeAt = 0; private static int outcome = -1;   // 0 hurt, 1 block, 2 parry, 3 heavy
    private static String warnKey; private static long warnStart, warnHit; private static boolean warnHeavy;
    private static boolean dirty, loaded;

    private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("meowgard").resolve("parry.json"); }

    public static void init() {
        Hud.Element e = Hud.add("rg_parry", "Parry Helper", 190, 150, () -> Config.get().ravengard.parryHelper, ParryHelper::draw);
        e.centered = true;
    }

    private static boolean on() { return Config.get().ravengard.parryHelper && RunTracker.inRun(); }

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
        if (dist < 0.5) return;   // your own swing (item.axe.swing at 0.1 m in his log)
        String mob = mobNear(mc, at);
        if (mob == null) return;
        cue(mc, mob + "|" + id, dist, now, id.startsWith("hypixel_ravengard:item.") && id.endsWith(".swing") && dist >= 1.5);
    }

    /** A possible attack cue: counted, logged, and a warning if it's a learned attack. */
    private static void cue(Minecraft mc, String key, double dist, long now, boolean guessable) {
        Long last = lastSeen.put(key, now);
        if (last != null && now - last < 300) return;
        moves.computeIfAbsent(key, k -> new Move()).seen++;
        recent.add(new Cue(now, key));
        Move m = moves.get(key);
        log(String.format(java.util.Locale.ROOT, "CUE %s %.1fm", key, dist));
        if (m.attack()) {
            warnKey = key; warnStart = now; warnHit = now + (long) m.delay; warnHeavy = m.isHeavy();
            log("WARN " + (warnHeavy ? "HEAVY " : "PARRY ") + key + " hit in " + Math.round(m.delay) + " ms, ping " + ping(mc));
        } else if (m.hits < 3 && guessable) {
            warnKey = key; warnStart = now; warnHit = now + GUESS_MS; warnHeavy = false;
            log("WARN GUESS " + key + " hit in " + GUESS_MS + " ms, ping " + ping(mc));
        }
        dirty = true;
    }

    /** Last pose of each mob arm/weapon part (entity id -> rounded rotation). */
    private static final Map<Integer, String> POSES = new HashMap<>();

    /**
     * Animations as cues: mobs are display parts the server rotates to animate them, and most attacks make no sound
     * before they land (his zombie fight: none at all). Each time an arm/weapon part of a mob within 6 blocks turns to
     * a new pose (rotation rounded to 0.25), "mob|pose:part:rotation" is a cue like a sound. Wind-up poses that come
     * before hits get learned; walking/idle poses don't (they're seen far more often than hits follow).
     */
    private static void poses(Minecraft mc, long now) {
        java.util.Set<Integer> present = new java.util.HashSet<>();
        for (Entity e : mc.level.getEntities((Entity) null, mc.player.getBoundingBox().inflate(6), x -> x instanceof Display.ItemDisplay)) {
            String model = LootHighlight.modelOf(e);
            if (model == null) continue;
            int i = model.indexOf(":entity/");
            if (i < 0) continue;
            String rest = model.substring(i + 8);
            int j = rest.indexOf('/');
            if (j < 0) continue;
            String mob = rest.substring(0, j), part = rest.substring(j + 1);
            if (!(part.contains("arm") || part.contains("item") || part.contains("sword") || part.contains("weapon"))) continue;
            org.joml.Quaternionfc q = null;
            var vals = e.getEntityData().getNonDefaultValues();
            if (vals != null) for (var v : vals) if (v.id() == 13 && v.value() instanceof org.joml.Quaternionfc r) q = r;
            String sig = q == null ? "0" : r4(q.x()) + "," + r4(q.y()) + "," + r4(q.z()) + "," + r4(q.w());
            present.add(e.getId());
            String old = POSES.put(e.getId(), sig);
            if (old != null && !old.equals(sig))
                cue(mc, mob + "|pose:" + part + ":" + sig, Math.sqrt(mc.player.distanceToSqr(e)), now, false);
        }
        POSES.keySet().retainAll(present);
    }

    /** Last position of each moving thing near you, and the ones already warned about. */
    private static final Map<Integer, Vec3> PREV = new HashMap<>();
    private static final java.util.Set<Integer> WARNED = new java.util.HashSet<>();

    /**
     * Ranged attacks (goblin pebbles, the flying skull: it hit him from 7-8 m with no animation): anything that isn't a
     * mob and flies fast (0.5+ blocks a tick) straight at you warns PARRY, timed by how fast it closes in. Each one
     * also goes in the log as PROJ (what it is) so the unknown ones can be checked.
     */
    private static void projectiles(Minecraft mc, long now) {
        java.util.Set<Integer> present = new java.util.HashSet<>();
        Vec3 me = mc.player.position().add(0, mc.player.getBbHeight() / 2, 0);
        for (Entity e : mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(16),
                x -> !(x instanceof net.minecraft.world.entity.LivingEntity) && !(x instanceof net.minecraft.world.entity.Interaction))) {
            present.add(e.getId());
            Vec3 pos = e.position(), prev = PREV.put(e.getId(), pos);
            if (prev == null || WARNED.contains(e.getId())) continue;
            Vec3 v = pos.subtract(prev);
            double sp2 = v.lengthSqr();
            if (sp2 < 0.25 || sp2 > 100) continue;   // 0.5..10 blocks a tick
            Vec3 r = me.subtract(pos);
            double t = r.dot(v) / sp2;              // ticks until it's closest to you
            if (t <= 0 || t > 20 || r.subtract(v.scale(t)).length() > 1.5) continue;
            WARNED.add(e.getId());
            String what = e.getType().getDescriptionId().replace("entity.minecraft.", "");
            String model = LootHighlight.modelOf(e);
            if (model != null) what += " " + model;
            long hit = now + Math.round(t * 50);
            log(String.format(java.util.Locale.ROOT, "PROJ %s %.1fm, %.2f blocks/tick, hits in %d ms", what, r.length(), Math.sqrt(sp2), hit - now));
            if (warnKey == null || warnHit < hit) { warnKey = "proj"; warnStart = now; warnHit = hit; warnHeavy = false; }
        }
        PREV.keySet().retainAll(present);
        WARNED.retainAll(present);
    }

    // ------------------------------------------------------------------ recorder (parry-rec.txt)

    /** One mob part's look at one tick: where it is, its rotation (data 13) and offset (data 11), only when it changed. */
    private record Snap(long t, int id, String grp, String mob, String part, double x, double y, double z, String rot, String off) {}
    private static final java.util.ArrayDeque<Snap> SNAPS = new java.util.ArrayDeque<>();
    private static final Map<Integer, String> LAST_SNAP = new HashMap<>();
    private static final Map<Integer, Snap> LATEST = new HashMap<>();   // every part's current look (also ones that don't move)

    /**
     * Freeze cue (from his parry-rec.txt, 29 moss_skeleton_knight hits): a mob's parts move every tick, then ALL stop
     * changing ~1000-1040 ms before every hit (parry, block, heavy or hurt alike). So: a mob within 6 m that was moving
     * for 300 ms+ and then has no part change for 150 ms warns PARRY, hit at the freeze + FREEZE_MS.
     */
    private static final long FREEZE_MS = 1020;
    private static final class Group { long runStart, last, warned; double x, z; String mob; }
    private static final Map<String, Group> GROUPS = new HashMap<>();

    private static void freezes(Minecraft mc, long now) {
        GROUPS.values().removeIf(g -> now - g.last > 5000);
        for (Group g : GROUPS.values()) {
            if (g.warned == g.last || now - g.last < 150 || now - g.last > 400 || g.last - g.runStart < 300) continue;
            double d = Math.hypot(mc.player.getX() - g.x, mc.player.getZ() - g.z);
            if (d > 6) continue;
            g.warned = g.last;
            String key = g.mob + "|freeze";
            moves.computeIfAbsent(key, k -> new Move()).seen++;
            recent.add(new Cue(g.last, key));
            long hit = g.last + FREEZE_MS;
            log(String.format(java.util.Locale.ROOT, "WARN FREEZE %s %.1fm hit in %d ms", g.mob, d, hit - now));
            if (warnKey == null || warnKey.startsWith("freeze") || warnHit < now) {
                warnKey = "freeze:" + g.mob; warnStart = now; warnHit = hit;
                Move m = moves.get(g.mob + "|freeze");
                warnHeavy = m != null && m.isHeavy();
            }
        }
    }

    /**
     * Always on in a run: every tick, each mob part within 8 blocks whose position/rotation/offset changed is kept for
     * 2.5 s. When a hit lands, the parts of the mob nearest you are written to config/meowgard/parry-rec.txt (the 2.5 s
     * before the hit, ms before it), so Kokito can send it and each mob's real wind-up can be found and built in.
     */
    private static void record(Minecraft mc, long now) {
        java.util.Set<Integer> present = new java.util.HashSet<>();
        for (Entity e : mc.level.getEntities((Entity) null, mc.player.getBoundingBox().inflate(8), x -> x instanceof Display.ItemDisplay)) {
            String model = LootHighlight.modelOf(e);
            if (model == null) continue;
            int i = model.indexOf(":entity/");
            if (i < 0) continue;
            String rest = model.substring(i + 8);
            int j = rest.indexOf('/');
            if (j < 0) continue;
            String rot = "-", off = "-";
            var vals = e.getEntityData().getNonDefaultValues();
            if (vals != null) for (var v : vals) {
                if (v.id() == 13 && v.value() instanceof org.joml.Quaternionfc q) rot = String.format(java.util.Locale.ROOT, "%.2f,%.2f,%.2f,%.2f", q.x(), q.y(), q.z(), q.w());
                else if (v.id() == 11 && v.value() instanceof org.joml.Vector3fc o) off = String.format(java.util.Locale.ROOT, "%.2f,%.2f,%.2f", o.x(), o.y(), o.z());
            }
            String sig = String.format(java.util.Locale.ROOT, "%.2f %.2f %.2f ", e.getX(), e.getY(), e.getZ()) + rot + " " + off;
            present.add(e.getId());
            if (sig.equals(LAST_SNAP.put(e.getId(), sig))) continue;
            // which mob a part belongs to: all parts of one mob ride the same root entity (from Ravengard Plus,
            // Apache-2.0, Bestiary.groups); parts riding nothing fall back to "same mob name within 1 block"
            Entity root = e.getRootVehicle();
            String grp = root != e ? "r" + root.getId() : null;
            if (grp == null) for (Snap o : LATEST.values())
                if (o.mob().equals(rest.substring(0, j)) && Math.hypot(o.x() - e.getX(), o.z() - e.getZ()) < 1) { grp = o.grp(); break; }
            if (grp == null) grp = "p" + e.getId();
            Snap sn = new Snap(now, e.getId(), grp, rest.substring(0, j), rest.substring(j + 1), e.getX(), e.getY(), e.getZ(), rot, off);
            SNAPS.add(sn);
            LATEST.put(e.getId(), sn);
            Group g = GROUPS.get(grp);
            if (g == null) { g = new Group(); g.mob = sn.mob(); g.runStart = now; GROUPS.put(grp, g); }
            if (now - g.last > 200) g.runStart = now;
            g.last = now; g.x = e.getX(); g.z = e.getZ();
        }
        LAST_SNAP.keySet().retainAll(present);
        LATEST.keySet().retainAll(present);
        while (!SNAPS.isEmpty() && now - SNAPS.peekFirst().t() > 2500) SNAPS.pollFirst();
    }

    private static void dumpRecording(Minecraft mc, String result) {
        if (mc.player == null || LATEST.isEmpty()) return;
        // the mob that hit you: the part nearest you at the hit; its other parts stand on the same spot
        Snap near = null; double best = 25;
        Map<Integer, Snap> latest = LATEST;
        for (Snap sn : latest.values()) {
            double d = mc.player.distanceToSqr(sn.x(), sn.y(), sn.z());
            if (d < best) { best = d; near = sn; }
        }
        if (near == null) return;
        java.util.Set<Integer> ids = new java.util.HashSet<>();
        for (Snap sn : latest.values())
            if (sn.grp().equals(near.grp())) ids.add(sn.id());
        StringBuilder b = new StringBuilder(String.format(java.util.Locale.ROOT, "== %s %s %.1fm ping %d group " + near.grp() + "\n",
            java.time.LocalDateTime.now().format(TIME), near.mob(), Math.sqrt(best), ping(mc)) + "   result " + result + "\n");
        for (int id : ids) { Snap sn = latest.get(id); b.append(String.format(java.util.Locale.ROOT, "  now %s rot %s off %s\n", sn.part(), sn.rot(), sn.off())); }
        for (Snap sn : SNAPS) if (ids.contains(sn.id()))
            b.append(String.format(java.util.Locale.ROOT, "%5d %s rot %s off %s\n", sn.t() - outcomeAt, sn.part(), sn.rot(), sn.off()));
        try {
            Path f = file().resolveSibling("parry-rec.txt");
            if (Files.exists(f) && Files.size(f) > 30_000_000) return;
            Files.writeString(f, b.toString(), java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
        } catch (Exception ignored) {}
    }

    private static String r4(float v) { return String.valueOf(Math.round(v * 4) / 4f); }

    public static void tick(Minecraft mc) {
        long now = System.currentTimeMillis();
        if (mc.player != null && mc.level != null && on()) { load(); poses(mc, now); projectiles(mc, now); record(mc, now); freezes(mc, now); }
        if (outcome >= 0 && now - outcomeAt > 150) {
            log("RESULT " + new String[]{"hurt", "block", "parry", "heavy"}[outcome]);
            dumpRecording(mc, new String[]{"hurt", "block", "parry", "heavy"}[outcome]);
            for (Iterator<Cue> it = recent.iterator(); it.hasNext(); ) {
                Cue c = it.next();
                long d = outcomeAt - c.t;
                if (d < 150 || d > 2500) continue;
                Move m = moves.get(c.key);
                m.delay = m.hits == 0 ? d : (m.delay * Math.min(m.hits, 9) + d) / (Math.min(m.hits, 9) + 1);
                m.hits++;
                m.vn++; m.sum += d; m.sumSq += (double) d * d;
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
            long pressAt = warnHit - ping(mc) - Config.get().ravengard.parryEarlyMs;
            left = Math.max(0, Math.min(1, (pressAt - now) / (float) Math.max(1, pressAt - warnStart)));
            heavy = warnHeavy;
        }
        String text = heavy ? "HEAVY" : left <= 0 ? "PARRY NOW" : "PARRY";
        int col = heavy ? 0xFFC060FF : left <= 0 ? RgStyle.GREEN : RgStyle.GOLD;
        int w = 60;
        int tw = mc.font.width(text);
        g.text(mc.font, text, (w - tw) / 2, 0, heavy || left <= 0 ? col : RgStyle.TEXT, true);
        RgStyle.bar(g, 0, 11, w, 2, left, col);
        return new int[]{w, 13};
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
