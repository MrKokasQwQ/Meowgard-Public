package dev.meowguard.ravenguard;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.meowguard.core.Config;
import dev.meowguard.core.SeeThroughBoxRenderer;
import dev.meowguard.core.WorldRender;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Ravenguard's loot and chests are item displays (a floating custom model) with an invisible clickable box (an
 * interaction entity) on the same block; decorations are item displays with no clickable box. Each clickable box that
 * has an item display on its block gets an outline. Mobs are also displays + a clickable box, but their models are
 * "hypixel_ravengard:entity/..." (only with the Mobs option), except sleeping mimics ("...mimic..."), drawn in the mimic colour.
 * Only in a dungeon (RunTracker.inRun: start message until death/leave). Through walls only if you turn that on. Only draws: nothing is sent.
 */
public final class LootHighlight {
    private LootHighlight() {}

    private static final List<Integer> TARGETS = new ArrayList<>();
    private static final Set<Integer> MIMICS = new HashSet<>(), MOBS = new HashSet<>();
    private static int tick;
    /** Sound hook (unused for now: mimic chests make no sound before you click them; checked in his logs). */
    public static void onSound(String id, double x, double y, double z) {}

    public static void init() { WorldRender.add(LootHighlight::render); }

    public static void tick(Minecraft mc) {
        if (++tick % 10 != 0) return;
        TARGETS.clear();
        MIMICS.clear();
        MOBS.clear();
        if (!Config.get().ravenguard.lootHighlight || !RunTracker.inRun() || mc.level == null || mc.player == null) return;
        AABB area = mc.player.getBoundingBox().inflate(48);
        Set<Long> displays = new HashSet<>();
        List<Entity> mobParts = new ArrayList<>(), mimicParts = new ArrayList<>();
        List<Interaction> boxes = new ArrayList<>();
        for (Entity e : mc.level.getEntities(mc.player, area, x -> x instanceof Display.ItemDisplay || x instanceof Interaction)) {
            if (e instanceof Interaction i) { boxes.add(i); continue; }
            String m = model(e);
            if (m != null && m.contains("/gameplay/entity/")) continue;   // skeleton spikes ("splinter"): not loot
            if (m != null && m.startsWith("hypixel_ravengard:entity/")) (m.contains("mimic") ? mimicParts : mobParts).add(e);
            else displays.add(e.blockPosition().asLong());
        }
        for (Interaction i : boxes) {
            AABB near = i.getBoundingBox().inflate(0.5);
            if (any(mimicParts, near)) { TARGETS.add(i.getId()); MIMICS.add(i.getId()); }
            else if (any(mobParts, near)) { if (Config.get().ravenguard.mobHighlight) { TARGETS.add(i.getId()); MOBS.add(i.getId()); } }
            else if (displays.contains(i.blockPosition().asLong())) TARGETS.add(i.getId());
        }
    }

    private static boolean any(List<Entity> parts, AABB box) {
        for (Entity e : parts) if (box.contains(e.position())) return true;
        return false;
    }

    /** The display's item_model ("hypixel_ravengard:item/..."), read from its synced data (the getter is private). */
    public static String modelOf(Entity e) { return model(e); }

    private static String model(Entity e) {
        var vals = e.getEntityData().getNonDefaultValues();
        if (vals != null) for (var v : vals)
            if (v.value() instanceof net.minecraft.world.item.ItemStack st) {
                var id = st.get(net.minecraft.core.component.DataComponents.ITEM_MODEL);
                return id == null ? null : id.toString();
            }
        return null;
    }

    private static void render(net.minecraft.client.renderer.state.level.CameraRenderState camera, org.joml.Matrix4fc view) {
        Minecraft mc = Minecraft.getInstance();
        if (TARGETS.isEmpty() || mc.level == null || !Config.get().ravenguard.lootHighlight) return;
        Vec3 cam = camera.pos;
        var buffers = WorldRender.buffers();
        Matrix4f pose = new Matrix4f(view);
        boolean walls = Config.get().ravenguard.lootThroughWalls;
        VertexConsumer quads = buffers.getBuffer(walls ? RenderTypes.textSeeThrough(dev.meowguard.cosmetics.Cosmetics.white()) : RenderTypes.text(dev.meowguard.cosmetics.Cosmetics.white()));
        for (int id : TARGETS) {
            Entity e = mc.level.getEntity(id);
            if (e == null) continue;
            var rg = Config.get().ravenguard;
            int c = MIMICS.contains(id) ? rg.mimicColor : MOBS.contains(id) ? rg.mobColor : rg.lootColor;
            float r = (c >> 16 & 255) / 255f, g = (c >> 8 & 255) / 255f, b = (c & 255) / 255f;
            AABB box = e.getBoundingBox().inflate(0.03);
            SeeThroughBoxRenderer.outline(quads, pose,
                (float) (box.minX - cam.x), (float) (box.minY - cam.y), (float) (box.minZ - cam.z),
                (float) (box.maxX - cam.x), (float) (box.maxY - cam.y), (float) (box.maxZ - cam.z), r, g, b, 1f);
        }
        buffers.endBatch();
    }
}
