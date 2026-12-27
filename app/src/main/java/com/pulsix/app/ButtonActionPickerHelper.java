package com.pulsix.app;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Shared helper for picking button actions, resolving installed launcher apps, and
 * formatting concise one-line gesture summaries across MainActivity, ConfigureActivity,
 * and ButtonEditBottomSheet.
 */
public final class ButtonActionPickerHelper {

    public interface SelectionCallback {
        void onActionChosen(ButtonAction action, String launchPackageName);
    }

    private static final class AppEntry {
        final String label;
        final String packageName;

        AppEntry(String label, String packageName) {
            this.label = label;
            this.packageName = packageName;
        }
    }

    private ButtonActionPickerHelper() {
    }

    public static void showActionPicker(
            Context context,
            LogicalButton button,
            PressGesture gesture,
            ButtonAction currentAction,
            SelectionCallback callback
    ) {
        List<ButtonAction> options = ButtonAction.optionsFor(gesture);
        String[] labels = new String[options.size()];
        int checkedIndex = 0;

        for (int i = 0; i < options.size(); i++) {
            ButtonAction option = options.get(i);
            labels[i] = option.getLabel();
            if (option == currentAction) {
                checkedIndex = i;
            }
        }

        new AlertDialog.Builder(context)
                .setTitle(button.getDisplayName() + " • " + gesture.getLabel())
                .setSingleChoiceItems(labels, checkedIndex, (dialog, which) -> {
                    ButtonAction chosen = options.get(which);
                    dialog.dismiss();
                    if (chosen == ButtonAction.LAUNCH_APP) {
                        showAppPicker(context, callback);
                    } else {
                        callback.onActionChosen(chosen, "");
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    public static void showAppPicker(Context context, SelectionCallback callback) {
        PackageManager pm = context.getPackageManager();
        Intent queryIntent = new Intent(Intent.ACTION_MAIN);
        queryIntent.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> resolved = pm.queryIntentActivities(queryIntent, 0);

        List<AppEntry> entries = new ArrayList<>();
        String selfPkg = context.getPackageName();
        for (ResolveInfo info : resolved) {
            if (info.activityInfo == null) {
                continue;
            }
            String pkg = info.activityInfo.packageName;
            if (selfPkg.equals(pkg)) {
                continue;
            }
            CharSequence label = info.loadLabel(pm);
            entries.add(new AppEntry(label != null ? label.toString() : pkg, pkg));
        }

        Collections.sort(entries, Comparator.comparing(a -> a.label.toLowerCase(Locale.getDefault())));
        if (entries.isEmpty()) {
            Toast.makeText(context, "No launchable apps found", Toast.LENGTH_SHORT).show();
            return;
        }

        String[] names = new String[entries.size()];
        for (int i = 0; i < entries.size(); i++) {
            names[i] = entries.get(i).label;
        }

        new AlertDialog.Builder(context)
                .setTitle("Select App to Launch")
                .setItems(names, (dialog, which) -> {
                    AppEntry picked = entries.get(which);
                    callback.onActionChosen(ButtonAction.LAUNCH_APP, picked.packageName);
                    Toast.makeText(context, "Selected: " + picked.label, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    public static String formatActionLabel(
            Context context,
            ButtonAction action,
            String launchPackage
    ) {
        if (action == null) {
            return ButtonAction.NONE.getLabel();
        }
        if (action == ButtonAction.LAUNCH_APP) {
            String appLabel = resolveAppLabel(context, launchPackage);
            return "App: " + (appLabel != null ? appLabel : "Pick app");
        }
        return action.getLabel();
    }

    public static String resolveAppLabel(Context context, String packageName) {
        if (packageName == null || packageName.isEmpty()) {
            return null;
        }
        try {
            PackageManager pm = context.getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString();
        } catch (Exception e) {
            return packageName;
        }
    }

    public static String getPrimaryActionLabel(
            Context context,
            PulsixSettings settings,
            LogicalButton button
    ) {
        return shortLabel(context, settings, button, PressGesture.SINGLE);
    }

    public static String buildConciseSummary(
            Context context,
            PulsixSettings settings,
            LogicalButton button
    ) {
        List<String> parts = new ArrayList<>();
        parts.add("1× " + shortLabel(context, settings, button, PressGesture.SINGLE));

        ButtonAction dbl = settings.getAction(button, PressGesture.DOUBLE);
        if (dbl.isAssigned()) {
            parts.add("2× " + shortLabel(context, settings, button, PressGesture.DOUBLE));
        }
        ButtonAction triple = settings.getAction(button, PressGesture.TRIPLE);
        if (triple.isAssigned()) {
            parts.add("3× " + shortLabel(context, settings, button, PressGesture.TRIPLE));
        }
        ButtonAction lng = settings.getAction(button, PressGesture.LONG);
        if (lng.isAssigned()) {
            parts.add("Hold " + shortLabel(context, settings, button, PressGesture.LONG));
        }
        return String.join(" · ", parts);
    }

    private static String shortLabel(
            Context context,
            PulsixSettings settings,
            LogicalButton button,
            PressGesture gesture
    ) {
        ButtonAction action = settings.getAction(button, gesture);
        switch (action) {
            case SYSTEM_DEFAULT:
                return "Default";
            case DO_NOTHING:
                return "Block";
            case PLAY_PAUSE:
                return "Play/Pause";
            case NEXT_TRACK:
                return "Next";
            case PREVIOUS_TRACK:
                return "Prev";
            case RESTART_TRACK:
                return "Restart";
            case FAST_FORWARD:
                return "+10s";
            case REWIND:
                return "-10s";
            case STOP_PLAYBACK:
                return "Stop";
            case TOGGLE_REPEAT:
                return "Repeat";
            case TOGGLE_SHUFFLE:
                return "Shuffle";
            case VOLUME_UP:
                return "Vol+";
            case VOLUME_DOWN:
                return "Vol−";
            case MUTE_MEDIA:
                return "Mute";
            case VOICE_ASSISTANT:
                return "Assistant";
            case TOGGLE_TORCH:
                return "Torch";
            case TAKE_SCREENSHOT:
                return "Screenshot";
            case LAUNCH_APP:
                String app = resolveAppLabel(context, settings.getLaunchPackage(button, gesture));
                return app != null ? app : "App";
            case GLOBAL_BACK:
                return "Back";
            case GLOBAL_HOME:
                return "Home";
            case GLOBAL_NOTIFICATIONS:
                return "Notifs";
            default:
                return action.getLabel();
        }
    }
}

