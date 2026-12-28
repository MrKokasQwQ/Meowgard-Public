package dev.meowgard.ravengard;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.meowgard.core.Config;
import dev.meowgard.core.SeeThroughBoxRenderer;
import dev.meowgard.core.WorldRender;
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
 * Ravengard's loot and chests are item displays (a floating custom model) with an invisible clickable box (an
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
    /** Chests / bags you (or anyone) opened this run: no outline any more. Interaction entity ids. */
    private static final Set<Integer> OPENED = new HashSet<>();

    /** chest.open plays next to a chest when it's opened (his sound logs: up to ~1.5 blocks off its middle). */
    public static void onSound(String id, double x, double y, double z) {
        if (!id.endsWith("block.chest.open")) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        AABB a = new AABB(x - 2, y - 2, z - 2, x + 2, y + 2, z + 2);
        Interaction best = null; double bd = 9;
        for (Entity e : mc.level.getEntities(mc.player, a, t -> t instanceof Interaction && TARGETS.contains(t.getId()))) {
            int i = e.getId();
            if (MOBS.contains(i) || MIMICS.contains(i) || BOSS.containsKey(i)) continue;
            double d = e.distanceToSqr(x, y, z);
            if (d < bd) { bd = d; best = (Interaction) e; }
        }
        if (best != null) { OPENED.add(best.getId()); TARGETS.remove((Integer) best.getId()); }
    }

    /** Every tick: clicking (use or attack) on a highlighted loot box counts as opening / picking it up. */
    private static void clicks(Minecraft mc) {
        if (!(mc.hitResult instanceof net.minecraft.world.phys.EntityHitResult h) || !(h.getEntity() instanceof Interaction i)) return;
        int id = i.getId();
        if (!TARGETS.contains(id) || MOBS.contains(id) || MIMICS.contains(id) || BOSS.containsKey(id)) return;
        if (mc.options.keyUse.isDown() || mc.options.keyAttack.isDown()) { OPENED.add(id); TARGETS.remove((Integer) id); }
    }

    private static final Set<Integer> VALUABLE = new HashSet<>(), CRAFT = new HashSet<>();
    private static final Set<Long> craftAt = new HashSet<>();
    private static final java.util.Map<Long, Integer> worth = new java.util.HashMap<>();

    public static void init() { WorldRender.add(LootHighlight::render); }

    public static void tick(Minecraft mc) {
        if (!RunTracker.inRun()) OPENED.clear();
        else if (mc.level != null) clicks(mc);
        if (++tick % 10 != 0) return;
        TARGETS.clear();
        MIMICS.clear();
        MOBS.clear();
        VALUABLE.clear();
        CRAFT.clear();
        craftAt.clear();
        worth.clear();
        GLOW.clear();
        FILL.clear();
        bossAt.clear();
        byPos.clear();
        if (!Config.get().ravengard.lootHighlight || !RunTracker.inRun() || mc.level == null || mc.player == null) return;
        AABB area = mc.player.getBoundingBox().inflate(48);
        Set<Long> displays = new HashSet<>();
        List<Entity> mobParts = new ArrayList<>(), mimicParts = new ArrayList<>(), bossParts = new ArrayList<>();
        BOSS.clear();
        List<Interaction> boxes = new ArrayList<>();
        Set<Long> door = new HashSet<>();
        for (Entity e : mc.level.getEntities(mc.player, area, x -> x instanceof Display.ItemDisplay || x instanceof Interaction)) {
            if (e instanceof Interaction i) { boxes.add(i); continue; }
            String m = model(e);
            if (m != null && m.contains("/gameplay/entity/")) continue;   // skeleton spikes ("splinter"): not loot
            if (m != null && m.contains("/doors/")) { var bp = e.blockPosition(); door.add(bp.asLong()); door.add(bp.above().asLong()); door.add(bp.below().asLong()); continue; }   // doors: never outlined
            // boss portal (his /mg look: model item/gameplay/portals/miniboss/boss_portal_goblin, leather_boots, 2x scale,
            // clickable box 3x5 below it); its colour = the item's dye (Hypixel recolours them), else green
            if (m != null && m.contains("boss_portal")) { if (Config.get().ravengard.bossPortal) bossParts.add(e); continue; }
            if (m != null && m.startsWith("hypixel_ravengard:entity/")) (m.contains("mimic") ? mimicParts : mobParts).add(e);
            else {
                displays.add(e.blockPosition().asLong());
                byPos.computeIfAbsent(e.blockPosition().asLong(), k -> new ArrayList<>()).add(e);
                int v = ItemValues.worldValue(e);
                if (v > 0) worth.merge(e.blockPosition().asLong(), v, Math::max);
                if (ItemValues.craftMaterial(e) || Salvage.wantedDisplay(e) || Salvage.unsalvagedDisplay(e)) craftAt.add(e.blockPosition().asLong());
            }
        }
        for (Interaction i : boxes) {
            AABB near = i.getBoundingBox().inflate(0.5);
            Entity boss = first(bossParts, i.getBoundingBox().inflate(0.5));
            if (boss != null) {
                TARGETS.add(i.getId());
                var dye = boss instanceof Display.ItemDisplay d ? d.getItemStack().get(net.minecraft.core.component.DataComponents.DYED_COLOR) : null;
                BOSS.put(i.getId(), BossSpots.color(model(boss), dye));
                bossAt.put(i.getId(), boss);
            }
            else if (OPENED.contains(i.getId()) || door.contains(i.blockPosition().asLong())) continue;
            else if (own(mimicParts, i)) { TARGETS.add(i.getId()); MIMICS.add(i.getId()); }
            else if (own(mobParts, i)) { if (Config.get().ravengard.mobHighlight) { TARGETS.add(i.getId()); MOBS.add(i.getId()); } }
            else if (displays.contains(i.blockPosition().asLong())) {
                TARGETS.add(i.getId());
                var rg = Config.get().ravengard;
                if (craftAt.contains(i.blockPosition().asLong())) CRAFT.add(i.getId());
                else if (rg.valuable && worth.getOrDefault(i.blockPosition().asLong(), 0) >= rg.valuableMin) VALUABLE.add(i.getId());
            }
        }
        for (Interaction i : boxes) if (TARGETS.contains(i.getId())) glow(i, mobParts, mimicParts);
        // boss portals: always glow + saved for the maps, even when no clickable box was matched to them
        for (Entity b : bossParts) {
            var dye = b instanceof Display.ItemDisplay d ? d.getItemStack().get(net.minecraft.core.component.DataComponents.DYED_COLOR) : null;
            int col = BossSpots.color(model(b), dye);
            GLOW.putIfAbsent(b.getId(), col);
            String bm = model(b);
            if (bm != null) BossSpots.seen(bm, b.getX(), b.getZ(), col);
        }
    }

    /** Outline colours (RGB) whose models also get a see-through fill ("Glow + fill"), for ItemLayerFillMixin. */
    private static final Set<Integer> FILL = new HashSet<>();
    public static int fillFor(int outline) { int c = outline & 0xFFFFFF; return FILL.contains(c) ? c | 0xFF000000 : 0; }

    /** Display entity id -> outline colour, for the "Glow" styles (MinecraftGlowMixin). */
    public static final java.util.Map<Integer, Integer> GLOW = new java.util.HashMap<>();
    private static final java.util.Map<Long, List<Entity>> byPos = new java.util.HashMap<>();

    /** 0 box, 1 filled box, 2 glow (outline of the model itself), 3 glow + filled box. */
    private static int style(int id) {
        var rg = Config.get().ravengard;
        return MIMICS.contains(id) ? rg.mimicStyle : MOBS.contains(id) ? rg.mobStyle : rg.lootStyle;
    }

    private static int colour(int id) {
        var rg = Config.get().ravengard;
        if (BOSS.containsKey(id)) return BOSS.get(id);
        return CRAFT.contains(id) ? rg.craftColor : VALUABLE.contains(id) ? rg.valuableColor : MIMICS.contains(id) ? rg.mimicColor : MOBS.contains(id) ? rg.mobColor : rg.lootColor;
    }

    private static void glow(Interaction i, List<Entity> mobParts, List<Entity> mimicParts) {
        int id = i.getId();
        if (style(id) < 2) return;
        List<Entity> parts = new ArrayList<>();
        AABB near = i.getBoundingBox().inflate(0.5);
        if (BOSS.containsKey(id)) parts.add(bossAt.get(id));
        else if (MIMICS.contains(id)) { for (Entity e : mimicParts) if (near.contains(e.position())) parts.add(e); }
        else if (MOBS.contains(id)) { for (Entity e : mobParts) if (near.contains(e.position())) parts.add(e); }
        else parts.addAll(byPos.getOrDefault(i.blockPosition().asLong(), List.of()));
        for (Entity e : parts) GLOW.put(e.getId(), colour(id));
        if (style(id) == 3) FILL.add(colour(id) & 0xFFFFFF);
    }

    /** Boss portal box id -> its colour, and its display. */
    private static final java.util.Map<Integer, Integer> BOSS = new java.util.HashMap<>();
    private static final java.util.Map<Integer, Entity> bossAt = new java.util.HashMap<>();

    private static Entity first(List<Entity> parts, AABB box) {
        for (Entity e : parts) if (box.contains(e.position())) return e;
        return null;
    }

    /** A mob's own clickable box: one of its parts stands in the middle of it (a door or chest next to a mob only touches it). */
    private static boolean own(List<Entity> parts, Interaction i) {
        for (Entity e : parts) {
            double dx = e.getX() - i.getX(), dz = e.getZ() - i.getZ(), dy = e.getY() - i.getY();
            if (dx * dx + dz * dz < 0.35 * 0.35 && dy > -0.5 && dy < i.getBbHeight() + 0.5) return true;
        }
        return false;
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
        if (TARGETS.isEmpty() || mc.level == null || !Config.get().ravengard.lootHighlight) return;
        Vec3 cam = camera.pos;
        var buffers = WorldRender.buffers();
        Matrix4f pose = new Matrix4f(view);
        boolean walls = Config.get().ravengard.lootThroughWalls;
        VertexConsumer quads = buffers.getBuffer(walls ? RenderTypes.textSeeThrough(dev.meowgard.cosmetics.Cosmetics.white()) : RenderTypes.text(dev.meowgard.cosmetics.Cosmetics.white()));
        for (int id : TARGETS) {
            Entity e = mc.level.getEntity(id);
            if (e == null) continue;
            var rg = Config.get().ravengard;
            int c = colour(id), st = style(id);
            if (st == 2) continue;   // glow only
            float r = (c >> 16 & 255) / 255f, g = (c >> 8 & 255) / 255f, b = (c & 255) / 255f;
            AABB box = e.getBoundingBox().inflate(0.03);
            if (st == 1) SeeThroughBoxRenderer.fill(quads, pose,
                (float) (box.minX - cam.x), (float) (box.minY - cam.y), (float) (box.minZ - cam.z),
                (float) (box.maxX - cam.x), (float) (box.maxY - cam.y), (float) (box.maxZ - cam.z), r, g, b, 0.25f);
            if (st == 3) continue;
            SeeThroughBoxRenderer.outline(quads, pose,
                (float) (box.minX - cam.x), (float) (box.minY - cam.y), (float) (box.minZ - cam.z),
                (float) (box.maxX - cam.x), (float) (box.maxY - cam.y), (float) (box.maxZ - cam.z), r, g, b, 1f);
        }
        buffers.endBatch();
    }
}
