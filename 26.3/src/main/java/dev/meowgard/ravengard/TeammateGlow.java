package dev.meowgard.ravengard;

import dev.meowgard.core.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

import java.util.HashSet;
import java.util.Set;

/** Teammate glow (Highlights): players standing where Hypixel's map shows a teammate marker glow on your screen. */
public final class TeammateGlow {
    private TeammateGlow() {}

    public static final Set<Integer> GLOW = new HashSet<>();

    public static void tick(Minecraft mc) {
        GLOW.clear();
        if (mc.player == null || mc.level == null || !RunTracker.inRun() || !Config.get().ravengard.teammateGlow) return;
        int[] tm = DungeonMap.teammates();
        for (Player p : mc.level.players()) {
            if (p == mc.player) continue;
            for (int k = 0; k + 3 < tm.length; k += 4) {
                double dx = p.getX() + 256 - tm[k], dz = p.getZ() + 256 - tm[k + 1];
                if (dx * dx + dz * dz < 16) { GLOW.add(p.getId()); break; }
            }
        }
    }

}
