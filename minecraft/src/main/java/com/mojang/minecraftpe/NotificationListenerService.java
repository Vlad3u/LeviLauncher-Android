package com.mojang.minecraftpe;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.IBinder;

/** Compatibility surface for the game: remote push notifications are disabled in this fork. */
public class NotificationListenerService extends Service {
    public native void nativePushNotificationReceived(int type, String title, String body, String payload);
    @Override public IBinder onBind(Intent intent) { return null; }
    public static void initialize(Context context) {}
    public static void initialize(Context context, String appId, String apiKey, String projectId, String senderId) {}
    public static String getDeviceRegistrationToken() { return ""; }
    public static void requestDeviceRegistrationToken(TokenCallback callback) {
        if (callback != null) callback.onToken("");
    }
    public static void setNativeReady(boolean ready) {}
    public static void onMinecraftForeground(Context context) {}
    public static void refreshDeviceRegistrationToken(Context context) {}
    public interface TokenCallback { void onToken(String token); }
}
