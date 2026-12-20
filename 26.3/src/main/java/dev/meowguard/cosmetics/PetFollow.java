package dev.meowguard.cosmetics;

import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;

/**
 * Makes the pet trail you like a SkyBlock pet: it moves at ~93% of your speed, so it drifts
 * behind while you run (never more than a leash away) and glides back next to you when you stop.
 * Purely visual, on your own screen; just a few doubles of state.
 */
final class PetFollow {
    private static final double SPEED = 0.93, LEASH = 2.5;
    private static double px, py, pz, lx, ly, lz;
    private static float yaw;
    private static long last;
    private static boolean init;

    private PetFollow() {}

    /** Returns {x, y, z, yawOffset} in the layer's local space (y up, feet at 0). */
    static float[] update(AvatarRenderState s, float hx, float hy, float hz) {
        long now = System.nanoTime();
        float dt = init ? (now - last) / 5e7f : 0;   // in ticks
        last = now;
        double th = Math.toRadians(180 - s.bodyRot), c = Math.cos(th), sn = Math.sin(th);
        double tx = s.x + hx * c + hz * sn, ty = s.y + hy, tz = s.z - hx * sn + hz * c;   // where it wants to be
        double moved = Math.sqrt(sq(s.x - lx) + sq(s.y - ly) + sq(s.z - lz));
        lx = s.x; ly = s.y; lz = s.z;
        double d = Math.sqrt(sq(tx - px) + sq(ty - py) + sq(tz - pz));
        if (!init || dt > 20 || d > 12) {   // first frame, back from first person, or teleported
            px = tx; py = ty; pz = tz; yaw = s.bodyRot; init = true;
            return new float[] {hx, hy, hz, 0};
        }
        dt = Math.min(dt, 3);
        double perTick = dt > 0 ? moved / dt : 0;
        double settle = d * (1 - Math.pow(0.9, dt)) * Math.max(0.12, 1 - perTick / 0.1);
        double step = Math.min(d, Math.max(SPEED * moved, settle));
        double ox = px, oz = pz;
        if (d > 1e-6) { px += (tx - px) * step / d; py += (ty - py) * step / d; pz += (tz - pz) * step / d; }
        d = Math.sqrt(sq(tx - px) + sq(ty - py) + sq(tz - pz));
        if (d > LEASH) { double k = LEASH / d; px = tx + (px - tx) * k; py = ty + (py - ty) * k; pz = tz + (pz - tz) * k; }
        // moving: it faces where it's going (towards you when it's catching up); still: the way you face
        double vx = px - ox, vz = pz - oz;
        float want = dt > 0 && vx * vx + vz * vz > sq(0.02 * dt) ? (float) Math.toDegrees(Math.atan2(-vx, vz)) : s.bodyRot;
        yaw += Mth.wrapDegrees(want - yaw) * (1 - (float) Math.pow(0.85, dt));
        double dx = px - s.x, dz = pz - s.z;
        return new float[] {(float) (c * dx - sn * dz), (float) (py - s.y), (float) (sn * dx + c * dz), Mth.wrapDegrees(s.bodyRot - yaw)};
    }

    private static double sq(double v) { return v * v; }
}
