package dev.meowgard.ravengard;

import dev.meowgard.core.Config;
import dev.meowgard.core.Hud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Storm (death wall) and exit portal timer, HUD "rg_timers". Hypixel doesn't send when the storm moves: the times below
 * were measured in recorded games by mooncake39's Ravenguard (MIT, ZoneTimer/PortalWindow): trios and solo differ.
 * Game time = Ravengard's own clock on the HUD line (#FEFD08 "mm:ss"). Portals spawn only while the storm stands still,
 * 3 per wave; chat says "An escape portal has spawned!" / "A cluster of escape portals have spawned!".
 */
public final class StormTimer {
    private StormTimer() {}

    private record Move(int start, int end) {}
    private static final List<Move> TRIOS = List.of(new Move(180, 360), new Move(480, 600), new Move(720, 840),
        new Move(870, 896), new Move(919, 942), new Move(957, 972));
    private static final List<Move> SOLO = List.of(new Move(180, 240), new Move(360, 420), new Move(540, 600),
        new Move(630, 656), new Move(679, 702), new Move(717, 732));
    private static final int[][] WAVES_TRIOS = {{360, 480}, {600, 720}, {840, 870}, {897, 919}};
    private static final int[][] WAVES_SOLO = {{240, 360}, {420, 540}, {600, 630}, {656, 679}};
    private static final Pattern CLOCK = Pattern.compile("(\\d{1,2}):(\\d{2})");

    private static int clock = -1;          // last seconds read from the HUD
    private static long clockAt;            // when it went up by one (exact second)
    private static final List<Character> portals = new ArrayList<>();   // 'S' single / 'C' cluster, this wave
    private static int portalWave = -1;
    private static float shownBar = 0;

    public static void register() {
        Hud.add("rg_timers", "Storm & Portals", 4, 200, () -> Config.get().ravengard.stormTimer && (Hud.editing || RunTracker.inRun()), StormTimer::draw);
    }

    private static boolean solo() { return "Solo".equals(RunTracker.mode); }

    public static void tick(Minecraft mc) {
        if (mc.level == null || !RunTracker.inRun()) { clock = -1; portals.clear(); portalWave = -1; return; }
        for (var team : mc.level.getScoreboard().getPlayerTeams()) {
            StringBuilder sb = new StringBuilder();
            team.getPlayerPrefix().visit((style, text) -> {
                if (style.getColor() != null && style.getColor().getValue() == 0xFEFD08) sb.append(text).append(' ');
                return java.util.Optional.empty();
            }, net.minecraft.network.chat.Style.EMPTY);
            Matcher m = CLOCK.matcher(sb);
            if (!m.find()) continue;
            int s = Integer.parseInt(m.group(1)) * 60 + Integer.parseInt(m.group(2));
            if (s != clock) { if (s == clock + 1 || clock < 0) clockAt = System.currentTimeMillis(); clock = s; }
            return;
        }
    }

    public static void onChat(String plain) {
        String t = plain.trim();
        char type = t.equals("An escape portal has spawned!") ? 'S' : t.equals("A cluster of escape portals have spawned!") ? 'C' : 0;
        if (type == 0) return;
        int w = wave(now());
        if (w != portalWave) { portals.clear(); portalWave = w; }
        if (portals.size() < 3) portals.add(type);
    }

    private static float now() { return clock < 0 ? -1 : clock + Math.min(1, (System.currentTimeMillis() - clockAt) / 1000f); }

    private static int wave(float now) {
        int[][] w = solo() ? WAVES_SOLO : WAVES_TRIOS;
        for (int i = 0; i < w.length; i++) if (now < w[i][1]) return i;
        return w.length - 1;
    }

    private static int[] draw(GuiGraphicsExtractor g, boolean preview) {
        float now = preview ? 200 : now();
        if (now < 0) return null;
        int W = 120;
        // storm row
        String label; int left; float prog; int col, labelCol = RgStyle.TEXT;
        List<Move> moves = solo() ? SOLO : TRIOS;
        Move cur = null; int stillSince = 0;
        for (Move m : moves) { if (now < m.end) { cur = m; break; } stillSince = m.end; }
        if (cur == null) { label = "Storm closed"; left = -1; prog = 1; col = RgStyle.DARK_RED; labelCol = RgStyle.MUTED; }
        else if (now < cur.start) { label = "Storm moves in"; left = (int) Math.ceil(cur.start - now); prog = (cur.start - now) / (float) (cur.start - stillSince); col = inWave(now) ? RgStyle.BLUE : RgStyle.MUTED; }
        else { label = cur == moves.getLast() ? "Storm closes in" : "Storm stops in"; left = (int) Math.ceil(cur.end - now); prog = (now - cur.start) / (float) (cur.end - cur.start); col = RgStyle.DARK_RED; labelCol = RgStyle.RED; }
        shownBar = preview ? prog : RgStyle.glide(shownBar, prog);
        int h = 26;
        RgStyle.panel(g, 0, 0, W, h);
        RgStyle.text(g, RgStyle.icon("\uE002"), 0, 0, RgStyle.TEXT);
        RgStyle.text(g, label, 11, 0, labelCol);
        if (left >= 0) { String tm = left / 60 + ":" + String.format("%02d", left % 60); RgStyle.text(g, tm, W - RgStyle.font().width(tm), 0, RgStyle.GOLD); }
        RgStyle.bar(g, 0, 10, W, 2, shownBar, col);
        // portal row
        int[][] waves = solo() ? WAVES_SOLO : WAVES_TRIOS;
        int w = wave(now);
        boolean open = now >= waves[w][0] && now < waves[w][1];
        if (!open && now >= waves[waves.length - 1][1]) RgStyle.text(g, "No more portals", 0, 16, RgStyle.MUTED);
        else if (!open) {
            int in = (int) Math.ceil(waves[w][0] - now);
            RgStyle.text(g, "Portals (wave " + (w + 1) + ") in", 0, 16, RgStyle.MUTED);
            String tm = in / 60 + ":" + String.format("%02d", in % 60);
            RgStyle.text(g, tm, W - RgStyle.font().width(tm), 16, RgStyle.GOLD);
        } else {
            RgStyle.text(g, "Portals wave " + (w + 1), 0, 16, RgStyle.TEXT);
            List<Character> seen = preview ? List.of('S', 'C') : portalWave == w ? portals : List.of();
            for (int i = 0; i < 3; i++) {
                String c = i < seen.size() ? String.valueOf(seen.get(i)) : "?";
                RgStyle.text(g, c, W - 30 + i * 10, 16, c.equals("S") ? 0xFF66D9FF : c.equals("C") ? 0xFFFF9F43 : RgStyle.MUTED);
            }
        }
        return new int[]{W, h};
    }

    private static boolean inWave(float now) {
        for (int[] w : solo() ? WAVES_SOLO : WAVES_TRIOS) if (now >= w[0] && now < w[1]) return true;
        return false;
    }
}
