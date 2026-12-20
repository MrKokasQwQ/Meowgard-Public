package dev.meowguard.debug;

import dev.meowguard.core.Chat;
import dev.meowguard.core.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

import java.nio.file.Files;

/**
 * /mg look: what you're looking at (block, its block entity) and every entity within 4 blocks of that spot (type, name,
 * synced data: display items, models...). Written to config/meowguard/look-dump.txt and copied. For finding out how
 * Ravenguard's pick-up-able loot differs from the decorations. Only reads; nothing is sent.
 */
public final class LookDump {
    private LookDump() {}

    public static void run() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        StringBuilder sb = new StringBuilder();
        HitResult hit = mc.player.pick(8, 1f, false);
        var spot = hit.getLocation();
        if (hit instanceof BlockHitResult b && hit.getType() == HitResult.Type.BLOCK) {
            var pos = b.getBlockPos();
            sb.append("== block ").append(pos.toShortString()).append('\n').append(mc.level.getBlockState(pos)).append('\n');
            var be = mc.level.getBlockEntity(pos);
            if (be != null) sb.append("block entity ").append(be.getType()).append(' ').append(be.components()).append('\n');
        }
        if (mc.hitResult instanceof EntityHitResult e) sb.append("== looking at entity ").append(e.getEntity().getType()).append('\n');
        sb.append("\n== entities near it\n");
        for (Entity e : mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(8), x -> x.position().distanceTo(spot) < 4)) {
            sb.append(e.getType()).append(" at ").append(e.blockPosition().toShortString()).append(" name ").append(e.getDisplayName().getString())
                .append(" size ").append(e.getBbWidth()).append('x').append(e.getBbHeight()).append('\n');
            var data = e.getEntityData().getNonDefaultValues();
            if (data != null) for (var v : data) {
                sb.append("   ").append(v.id()).append(": ").append(v.value());
                if (v.value() instanceof net.minecraft.world.item.ItemStack st) sb.append(" model ").append(st.get(net.minecraft.core.component.DataComponents.ITEM_MODEL));
                sb.append('\n');
            }
        }
        String out = sb.toString();
        try { Files.createDirectories(Config.DIR); Files.writeString(Config.DIR.resolve("look-dump.txt"), out); } catch (Exception ignored) {}
        mc.keyboardHandler.setClipboard(out);
        Chat.info("Look dump copied, and saved to config/meowguard/look-dump.txt. Send it to Claude.");
    }
}
