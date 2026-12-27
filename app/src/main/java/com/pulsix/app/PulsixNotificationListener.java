package com.pulsix.app;

import android.content.ComponentName;
import android.content.Context;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;
import android.util.Log;

/**
 * Provides Notification Listener authorization required by Android's MediaSessionManager
 * to inspect and control active music players (Spotify, YouTube Music, etc.).
 */
public class PulsixNotificationListener extends NotificationListenerService {

    private static final String TAG = "PulsixMedia";

    public static boolean isEnabled(Context context) {
        String flat = Settings.Secure.getString(
                context.getContentResolver(),
                "enabled_notification_listeners"
        );
        if (TextUtils.isEmpty(flat)) {
            return false;
        }
        ComponentName expected = new ComponentName(context, PulsixNotificationListener.class);
        TextUtils.SimpleStringSplitter splitter = new TextUtils.SimpleStringSplitter(':');
        splitter.setString(flat);
        while (splitter.hasNext()) {
            ComponentName enabled = ComponentName.unflattenFromString(splitter.next());
            if (expected.equals(enabled)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        Log.d(TAG, "Notification access connected");
    }

    @Override
    public void onListenerDisconnected() {
        super.onListenerDisconnected();
        Log.d(TAG, "Notification access disconnected");
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        // Not needed; listener binding grants MediaSessionManager access.
    }
}
