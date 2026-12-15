package org.levimc.launcher.core.discord;

/**
 * JNI compatibility declarations retained for the pinned upstream gxcore binary.
 * No Discord presence lifecycle or SDK calls are enabled in this fork.
 */
final class DiscordPresenceNative {
    private DiscordPresenceNative() {}

    static native long create(long applicationId);
    static native void update(long handle, String details, String state, long startedAt, String largeImage);
    static native void tick(long handle);
    static native void destroy(long handle);
}
