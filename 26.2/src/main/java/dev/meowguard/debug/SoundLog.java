package dev.meowguard.debug;

import dev.meowguard.core.Chat;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Map;

/**
 * `/mg sounds`: logs the sounds the server plays within 16 blocks (even with your volume off), to chat and
 * config/meowguard/sounds.txt, each with what's next to it (e.g. a chest's model). For finding out if mimics make a
 * sound. Also logs when a mob part changes (its model, dye colour or glow), e.g. eyes turning purple before a
 * heavy attack. Only reads what the server already sends; nothing is sent. Off after a restart.
 */
public final class SoundLog {
    private SoundLog() {}

    private static boolean on;
    private static final Map<String, Long> LAST = new HashMap<>();

    private static final Map<Integer, String> PARTS = new HashMap<>();
    private static final Map<Integer, Long> SEEN = new HashMap<>();
    private static final Map<Integer, Boolean> SHOWN = new HashMap<>();
    private static final Map<Integer, String> DATA = new HashMap<>();
    private static final Set<Integer> NEW = new HashSet<>();
    private static long onSince;

    public static void toggle() {
        on = !on;
        PARTS.clear(); SEEN.clear(); NEW.clear(); SHOWN.clear(); DATA.clear();
        onSince = System.currentTimeMillis();
        Chat.info(on ? "Logging sounds within 16 blocks (to chat and config/meowguard/sounds.txt). §7/mg sounds again to stop."
            : "Stopped logging sounds.");
    }

    /** Every tick while logging: mob parts (displays with an entity/ model) within 16 blocks whose look changed. */
    public static void tick(Minecraft mc) {
        if (!on || mc.player == null || mc.level == null) return;
        long now = System.currentTimeMillis();
        List<Entity> all = mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(16), x -> !(x instanceof net.minecraft.world.entity.player.Player));
        List<Vec3> oldParts = new ArrayList<>();   // mob parts known for a second or more
        Set<Integer> present = new HashSet<>();
        for (Entity e : all) {
            present.add(e.getId());
            Long first = SEEN.putIfAbsent(e.getId(), now);
            if (!(e instanceof Display.ItemDisplay)) continue;
            net.minecraft.world.item.ItemStack st = null;
            int glow = -1;   // Display's glow colour override (synced data 22)
            float scale = 1;  // synced data 12: the part's scale (hidden parts like slash_purple sit at 0.002)
            var vals = e.getEntityData().getNonDefaultValues();
            if (vals != null) for (var v : vals) {
                if (v.value() instanceof net.minecraft.world.item.ItemStack s) st = s;
                else if (v.id() == 22 && v.value() instanceof Integer i) glow = i;
                else if (v.id() == 12 && v.value() instanceof org.joml.Vector3fc sc) scale = Math.max(sc.x(), Math.max(sc.y(), sc.z()));
            }
            if (st == null) continue;
            var model = st.get(net.minecraft.core.component.DataComponents.ITEM_MODEL);
            if (model == null || !model.getPath().startsWith("entity/")) continue;
            if (first != null && now - first > 1000) oldParts.add(e.position());
            var dye = st.get(net.minecraft.core.component.DataComponents.DYED_COLOR);
            var cmd = st.get(net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA);
            String sig = model.getPath() + " item " + st.getItem() + " dye " + (dye == null ? "none" : String.format("#%06X", dye.rgb()))
                + " glow " + (e.isCurrentlyGlowing() ? "on" : "off") + (glow == -1 ? "" : String.format(" #%06X", glow & 0xFFFFFF))
                + (cmd == null ? "" : " cmd " + cmd);   // custom model data: often how textures (e.g. purple eyes) are switched
            // every other synced value (not the movement ones 8..14, not the item: that's the PART line)
            StringBuilder other = new StringBuilder();
            if (vals != null) for (var v : vals) if ((v.id() < 8 || v.id() > 14) && v.id() != 23) other.append(v.id()).append('=').append(v.value()).append(' ');
            String oldOther = DATA.put(e.getId(), other.toString());
            if (oldOther != null && !oldOther.equals(other.toString()))
                write(mc, "DATA " + model.getPath() + ": " + oldOther.trim() + "  ->  " + other.toString().trim());
            boolean shown = scale > 0.05f;
            Boolean was = SHOWN.put(e.getId(), shown);
            if (was != null && was != shown) write(mc, (shown ? "SHOW " : "HIDE ") + model.getPath()
                + String.format(java.util.Locale.ROOT, " at %.1f %.1f %.1f", e.getX(), e.getY(), e.getZ()));
            String old = PARTS.put(e.getId(), sig);
            if (old != null && !old.equals(sig) && !(old.contains("#FF6666") || sig.contains("#FF6666"))) write(mc, "PART " + old + "  ->  " + sig.substring(sig.indexOf(" item ") + 1));
        }
        // things that appear next to a mob that was already there (e.g. purple eyes before a heavy attack)
        if (now - onSince > 2000) for (Entity e : all) {
            Long seen = SEEN.get(e.getId());
            if (seen == null || seen != now) continue;   // only things that showed up this tick
            boolean byMob = false;
            for (Vec3 p : oldParts) if (p.distanceToSqr(e.position()) < 9) { byMob = true; break; }
            if (!byMob) continue;
            NEW.add(e.getId());
            write(mc, "NEW " + describe(e) + String.format(java.util.Locale.ROOT, " at %.1f %.1f %.1f", e.getX(), e.getY(), e.getZ()));
        }
        for (var it = NEW.iterator(); it.hasNext(); ) {
            int id = it.next();
            if (!present.contains(id)) { it.remove(); write(mc, "GONE #" + id); }
        }
        SEEN.keySet().retainAll(present);
        SHOWN.keySet().retainAll(present);
        DATA.keySet().retainAll(present);
    }

    /** Type and look of an entity: a display's model or text, else its type. Also its id, to match GONE lines. */
    private static String describe(Entity e) {
        StringBuilder sb = new StringBuilder("#" + e.getId() + " " + e.getType().getDescriptionId().replace("entity.minecraft.", ""));
        var vals = e.getEntityData().getNonDefaultValues();
        if (vals != null) for (var v : vals) {
            if (v.value() instanceof net.minecraft.world.item.ItemStack st)
                sb.append(" model ").append(st.get(net.minecraft.core.component.DataComponents.ITEM_MODEL));
            else if (v.value() instanceof net.minecraft.network.chat.Component c) sb.append(" text ").append(c);
        }
        return sb.toString();
    }

    /** Particles the server sends within 16 blocks (e.g. coloured eyes before a heavy attack), once a second per kind+spot. */
    public static void particle(net.minecraft.core.particles.ParticleOptions opt, double x, double y, double z, int count) {
        Minecraft mc = Minecraft.getInstance();
        if (!on || mc.player == null || mc.level == null) return;
        Vec3 at = new Vec3(x, y, z);
        if (mc.player.distanceToSqr(at) > 256) return;
        String id = String.valueOf(net.minecraft.core.registries.BuiltInRegistries.PARTICLE_TYPE.getKey(opt.getType()));
        String extra = opt instanceof net.minecraft.core.particles.DustParticleOptions d ? String.format(" #%02X%02X%02X", (int) (d.getColor().x * 255), (int) (d.getColor().y * 255), (int) (d.getColor().z * 255)) : "";
        long now = System.currentTimeMillis();
        Long last = LAST.put("p" + id + extra + (int) x + "," + (int) y + "," + (int) z, now);
        if (last != null && now - last < 1000) return;
        String near = nearModel(mc, at);
        write(mc, String.format(java.util.Locale.ROOT, "PARTICLE %s%s x%d at %.1f %.1f %.1f%s", id, extra, count, x, y, z,
            near != null ? " near " + near : ""));
    }

    /** To the file only: chat lines made the game lag in fights (Kokito). */
    private static void write(Minecraft mc, String line) {
        try {
            Path p = mc.gameDirectory.toPath().resolve("config/meowguard/sounds.txt");
            Files.createDirectories(p.getParent());
            Files.writeString(p, String.format(java.util.Locale.ROOT, "%1$tT.%1$tL ", System.currentTimeMillis()) + line + "\n",
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (Exception ignored) {}
    }

    /** Called on the main thread from the sound packet handlers. */
    public static void heard(Holder<SoundEvent> sound, double x, double y, double z, Entity from) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        String id = sound.unwrapKey().map(k -> k.identifier().toString()).orElseGet(() -> sound.value().location().toString());
        dev.meowguard.ravenguard.LootHighlight.onSound(id, x, y, z);
        dev.meowguard.ravenguard.ParryHelper.onSound(id, x, y, z);
        if (!on) return;
        Vec3 at = new Vec3(x, y, z);
        double dist = Math.sqrt(mc.player.distanceToSqr(at));
        if (dist > 16) return;
        long now = System.currentTimeMillis();
        String key = id + (int) x + "," + (int) y + "," + (int) z;
        Long last = LAST.put(key, now);
        if (last != null && now - last < 1000) return;   // same sound, same spot: once a second
        String near = nearModel(mc, at);
        String line = String.format(java.util.Locale.ROOT, "%s at %.1f %.1f %.1f (%.0fm)%s%s", id, x, y, z, dist,
            from != null ? " from " + from.getType().getDescriptionId() : "", near != null ? " near " + near : "");
        write(mc, line);
    }

    /** The model of the closest item display within 1.5 blocks (shortened), or null. */
    private static String nearModel(Minecraft mc, Vec3 at) {
        String best = null;
        double bestD = 2.25;
        for (Entity e : mc.level.getEntities((Entity) null, new AABB(at, at).inflate(1.5), x -> x instanceof Display.ItemDisplay)) {
            double d = e.position().distanceToSqr(at);
            if (d >= bestD) continue;
            for (var v : e.getEntityData().getNonDefaultValues() == null ? java.util.List.<net.minecraft.network.syncher.SynchedEntityData.DataValue<?>>of() : e.getEntityData().getNonDefaultValues())
                if (v.value() instanceof net.minecraft.world.item.ItemStack st) {
                    var m = st.get(net.minecraft.core.component.DataComponents.ITEM_MODEL);
                    if (m != null) { best = m.toString().replace("hypixel_ravengard:", ""); bestD = d; }
                }
        }
        return best;
    }
}
