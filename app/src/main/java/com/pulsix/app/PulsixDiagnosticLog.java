package com.pulsix.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Rolling on-device diagnostic log for troubleshooting OEM headphone hardware differences.
 */
public class PulsixDiagnosticLog {

    private static final String PREFS = "PulsixDiagnostics";
    private static final String KEY_LOGS = "entries";
    private static final int MAX_LENGTH = 20000;

    public static synchronized void add(Context context, String message) {
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);

        String time = new SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault())
                .format(new Date());

        String oldLogs = prefs.getString(KEY_LOGS, "");
        String newLogs = oldLogs + time + " | " + message + "\n";

        if (newLogs.length() > MAX_LENGTH) {
            int cut = newLogs.length() - MAX_LENGTH;
            int nextLine = newLogs.indexOf('\n', cut);
            newLogs = nextLine > 0 ? newLogs.substring(nextLine + 1) : newLogs.substring(cut);
        }

        prefs.edit().putString(KEY_LOGS, newLogs).apply();
    }

    public static String get(Context context) {
        String header = "Device: " + Build.MANUFACTURER + " " + Build.MODEL
                + " (Android " + Build.VERSION.RELEASE + ", SDK " + Build.VERSION.SDK_INT + ")\n"
                + "Accessibility enabled: " + PulsixAccessibilityService.isServiceEnabled(context) + "\n"
                + "Notification access: " + PulsixNotificationListener.isEnabled(context) + "\n"
                + "--------------------------------------------------\n";
        String body = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_LOGS, "No button events logged yet.");
        return header + body;
    }

    public static void clear(Context context) {
        context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_LOGS)
                .apply();
    }
}
