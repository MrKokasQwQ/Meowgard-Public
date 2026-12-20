package dev.meowguard.items;

/** The scroll wheel moves the hovered item's tooltip up/down (no setting: it's just there, like vanilla things). */
public final class TooltipScroll {
    private TooltipScroll() {}

    private static int offset, lastW, lastH, min, max;
    private static long drawnAt;

    /** How far to move this tooltip from where the game put it (y). A different tooltip starts where the game puts it. */
    public static int offset(int y, int w, int h, int screenH) {
        if (w != lastW || h != lastH) { offset = 0; lastW = w; lastH = h; }
        // it may go from its top at the top of the screen to its bottom at the bottom (either way round when it's taller)
        int a = 4 - y, b = screenH - 4 - h - y;
        min = Math.min(Math.min(a, b), 0);
        max = Math.max(Math.max(a, b), 0);
        drawnAt = System.currentTimeMillis();
        offset = Math.max(min, Math.min(max, offset));
        return offset;
    }

    /** The wheel while a tooltip shows: true if it was used. Wheel up shows the top, wheel down the bottom. */
    public static boolean scroll(double amount) {
        if (System.currentTimeMillis() - drawnAt > 200 || min == max) return false;
        offset = Math.max(min, Math.min(max, offset + (int) Math.round(amount * 20)));
        return true;
    }
}
