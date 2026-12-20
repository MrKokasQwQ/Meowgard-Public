package dev.meowguard.core;

import net.fabricmc.loader.api.FabricLoader;

/** Public build: no auto-updates. New versions are on the GitHub releases page. */
public final class Updater {
    public static String status() { return "Get new versions from the GitHub releases page"; }
    public static String version() {
        return FabricLoader.getInstance().getModContainer("meowguard").map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("0");
    }
    public static void init() {}
    public static void tick() {}
    public static void check(boolean manual) {}
}
