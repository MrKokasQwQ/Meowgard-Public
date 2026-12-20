package dev.meowguard.core;

/** Public build: no allowed list and no launch reports. Nothing is ever sent anywhere. */
public final class Access {
    public static volatile boolean locked = false;
    public static void init() {}
}
