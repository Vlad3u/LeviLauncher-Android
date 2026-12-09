package org.levimc.launcher.core.discord;

import android.app.Application;

/** Discord integration is intentionally unavailable in this build. */
public final class DiscordPresence {
    private DiscordPresence() {}
    public static void initialize(Application application) {}
    public static boolean isConfigured() { return false; }
    public static void refresh() {}
    public static void shutdown() {}
}
