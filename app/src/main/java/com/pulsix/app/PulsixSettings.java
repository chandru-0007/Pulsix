package com.pulsix.app;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Persists all user-defined button mappings, timing thresholds, compatibility switches,
 * and learned headphone/phone device descriptors.
 */
public class PulsixSettings implements ButtonGestureDetector.ConfigProvider {

    public static final String PREFS_NAME = "PulsixSettings";

    private static final String KEY_MIGRATED_V2 = "migrated_v2";
    private static final String KEY_REQUIRE_WIRED = "require_wired_connection";
    private static final String KEY_PRESERVE_CALLS = "preserve_during_calls";
    private static final String KEY_ALLOW_SHARED_VOL = "allow_shared_internal_volume";
    private static final String KEY_DOUBLE_TAP_MS = "double_tap_window_ms";
    private static final String KEY_LONG_PRESS_MS = "long_press_time_ms";
    private static final String KEY_HEADSET_DESCRIPTORS = "known_headset_descriptors";
    private static final String KEY_BLOCKED_PHONE_DESCRIPTORS = "blocked_phone_descriptors";
    private static final String KEY_DEVICE_LABELS_PREFIX = "device_label_";

    public static final long DEFAULT_DOUBLE_TAP_MS = 350L;
    public static final long DEFAULT_LONG_PRESS_MS = 550L;

    private final SharedPreferences prefs;

    public PulsixSettings(Context context) {
        this.prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        migrateLegacyPreferencesIfNeeded();
    }

    private static String actionKey(LogicalButton button, PressGesture gesture) {
        return "action_" + button.getPrefPrefix() + "_" + gesture.getKeySuffix();
    }

    private static String launchPkgKey(LogicalButton button, PressGesture gesture) {
        return "launch_pkg_" + button.getPrefPrefix() + "_" + gesture.getKeySuffix();
    }

    private void migrateLegacyPreferencesIfNeeded() {
        if (prefs.getBoolean(KEY_MIGRATED_V2, false)) {
            return;
        }
        SharedPreferences.Editor editor = prefs.edit();

        if (!prefs.contains(actionKey(LogicalButton.PLAY_PAUSE, PressGesture.SINGLE))) {
            ButtonAction playSingle = mapLegacySpinnerIndex(
                    prefs.getInt("playSingle", 0), ButtonAction.PLAY_PAUSE);
            ButtonAction playLong = mapLegacySpinnerIndex(
                    prefs.getInt("playLong", 3), ButtonAction.TOGGLE_REPEAT);
            ButtonAction volUp = mapLegacySpinnerIndex(
                    prefs.getInt("volumeUp", 1), ButtonAction.NEXT_TRACK);
            ButtonAction volDown = mapLegacySpinnerIndex(
                    prefs.getInt("volumeDown", 2), ButtonAction.PREVIOUS_TRACK);

            editor.putString(actionKey(LogicalButton.PLAY_PAUSE, PressGesture.SINGLE),
                    playSingle.getId());
            editor.putString(actionKey(LogicalButton.PLAY_PAUSE, PressGesture.DOUBLE),
                    ButtonAction.NEXT_TRACK.getId());
            editor.putString(actionKey(LogicalButton.PLAY_PAUSE, PressGesture.TRIPLE),
                    ButtonAction.RESTART_TRACK.getId());
            editor.putString(actionKey(LogicalButton.PLAY_PAUSE, PressGesture.LONG),
                    playLong.getId());

            editor.putString(actionKey(LogicalButton.VOLUME_UP, PressGesture.SINGLE),
                    volUp.getId());
            editor.putString(actionKey(LogicalButton.VOLUME_DOWN, PressGesture.SINGLE),
                    volDown.getId());
        }

        editor.putBoolean(KEY_MIGRATED_V2, true);
        editor.apply();
    }

    private static ButtonAction mapLegacySpinnerIndex(int idx, ButtonAction fallback) {
        switch (idx) {
            case 0:
                return ButtonAction.PLAY_PAUSE;
            case 1:
                return ButtonAction.NEXT_TRACK;
            case 2:
                return ButtonAction.PREVIOUS_TRACK;
            case 3:
                return ButtonAction.TOGGLE_REPEAT;
            case 4:
                return ButtonAction.VOLUME_UP;
            case 5:
                return ButtonAction.VOLUME_DOWN;
            case 6:
                return ButtonAction.DO_NOTHING;
            default:
                return fallback;
        }
    }

    public static ButtonAction getDefaultAction(LogicalButton button, PressGesture gesture) {
        switch (button) {
            case PLAY_PAUSE:
                switch (gesture) {
                    case SINGLE:
                        return ButtonAction.PLAY_PAUSE;
                    case DOUBLE:
                        return ButtonAction.NEXT_TRACK;
                    case TRIPLE:
                        return ButtonAction.RESTART_TRACK;
                    case LONG:
                        return ButtonAction.TOGGLE_REPEAT;
                }
                break;
            case VOLUME_UP:
                return gesture == PressGesture.SINGLE
                        ? ButtonAction.NEXT_TRACK
                        : ButtonAction.NONE;
            case VOLUME_DOWN:
                return gesture == PressGesture.SINGLE
                        ? ButtonAction.PREVIOUS_TRACK
                        : ButtonAction.NONE;
            case DEDICATED_NEXT:
            case DEDICATED_PREVIOUS:
                return gesture == PressGesture.SINGLE
                        ? ButtonAction.SYSTEM_DEFAULT
                        : ButtonAction.NONE;
        }
        return ButtonAction.NONE;
    }

    @Override
    public ButtonAction getAction(LogicalButton button, PressGesture gesture) {
        ButtonAction fallback = getDefaultAction(button, gesture);
        String stored = prefs.getString(actionKey(button, gesture), null);
        return ButtonAction.fromId(stored, fallback);
    }

    public void setAction(LogicalButton button, PressGesture gesture, ButtonAction action) {
        prefs.edit().putString(actionKey(button, gesture), action.getId()).apply();
    }

    public String getLaunchPackage(LogicalButton button, PressGesture gesture) {
        return prefs.getString(launchPkgKey(button, gesture), "");
    }

    public void setLaunchPackage(LogicalButton button, PressGesture gesture, String packageName) {
        prefs.edit().putString(
                launchPkgKey(button, gesture),
                packageName != null ? packageName : ""
        ).apply();
    }

    public void applyMediaSkipperPreset() {
        SharedPreferences.Editor editor = prefs.edit();
        editor.putString(actionKey(LogicalButton.PLAY_PAUSE, PressGesture.SINGLE),
                ButtonAction.PLAY_PAUSE.getId());
        editor.putString(actionKey(LogicalButton.PLAY_PAUSE, PressGesture.DOUBLE),
                ButtonAction.NEXT_TRACK.getId());
        editor.putString(actionKey(LogicalButton.PLAY_PAUSE, PressGesture.TRIPLE),
                ButtonAction.RESTART_TRACK.getId());
        editor.putString(actionKey(LogicalButton.PLAY_PAUSE, PressGesture.LONG),
                ButtonAction.TOGGLE_REPEAT.getId());

        editor.putString(actionKey(LogicalButton.VOLUME_UP, PressGesture.SINGLE),
                ButtonAction.NEXT_TRACK.getId());
        editor.putString(actionKey(LogicalButton.VOLUME_UP, PressGesture.DOUBLE),
                ButtonAction.VOLUME_UP.getId());
        editor.putString(actionKey(LogicalButton.VOLUME_UP, PressGesture.TRIPLE),
                ButtonAction.NONE.getId());
        editor.putString(actionKey(LogicalButton.VOLUME_UP, PressGesture.LONG),
                ButtonAction.VOLUME_UP.getId());

        editor.putString(actionKey(LogicalButton.VOLUME_DOWN, PressGesture.SINGLE),
                ButtonAction.PREVIOUS_TRACK.getId());
        editor.putString(actionKey(LogicalButton.VOLUME_DOWN, PressGesture.DOUBLE),
                ButtonAction.VOLUME_DOWN.getId());
        editor.putString(actionKey(LogicalButton.VOLUME_DOWN, PressGesture.TRIPLE),
                ButtonAction.NONE.getId());
        editor.putString(actionKey(LogicalButton.VOLUME_DOWN, PressGesture.LONG),
                ButtonAction.VOLUME_DOWN.getId());

        editor.putString(actionKey(LogicalButton.DEDICATED_NEXT, PressGesture.SINGLE),
                ButtonAction.SYSTEM_DEFAULT.getId());
        editor.putString(actionKey(LogicalButton.DEDICATED_NEXT, PressGesture.LONG),
                ButtonAction.NONE.getId());
        editor.putString(actionKey(LogicalButton.DEDICATED_PREVIOUS, PressGesture.SINGLE),
                ButtonAction.SYSTEM_DEFAULT.getId());
        editor.putString(actionKey(LogicalButton.DEDICATED_PREVIOUS, PressGesture.LONG),
                ButtonAction.NONE.getId());
        editor.apply();
    }

    public void applyNormalPassThroughPreset() {
        SharedPreferences.Editor editor = prefs.edit();
        for (LogicalButton button : LogicalButton.values()) {
            for (PressGesture gesture : PressGesture.values()) {
                ButtonAction action = gesture == PressGesture.SINGLE
                        ? ButtonAction.SYSTEM_DEFAULT
                        : ButtonAction.NONE;
                editor.putString(actionKey(button, gesture), action.getId());
            }
        }
        editor.apply();
    }

    public boolean isRequireWiredConnection() {
        return prefs.getBoolean(KEY_REQUIRE_WIRED, true);
    }

    public void setRequireWiredConnection(boolean requireWired) {
        prefs.edit().putBoolean(KEY_REQUIRE_WIRED, requireWired).apply();
    }

    public boolean isPreserveDuringCalls() {
        return prefs.getBoolean(KEY_PRESERVE_CALLS, true);
    }

    public void setPreserveDuringCalls(boolean preserve) {
        prefs.edit().putBoolean(KEY_PRESERVE_CALLS, preserve).apply();
    }

    public boolean isAllowSharedInternalVolumeDevice() {
        return prefs.getBoolean(KEY_ALLOW_SHARED_VOL, false);
    }

    public void setAllowSharedInternalVolumeDevice(boolean allow) {
        prefs.edit().putBoolean(KEY_ALLOW_SHARED_VOL, allow).apply();
    }

    @Override
    public long getDoubleTapWindowMs() {
        return prefs.getLong(KEY_DOUBLE_TAP_MS, DEFAULT_DOUBLE_TAP_MS);
    }

    public void setDoubleTapWindowMs(long ms) {
        prefs.edit().putLong(KEY_DOUBLE_TAP_MS, ms).apply();
    }

    @Override
    public long getLongPressTimeMs() {
        return prefs.getLong(KEY_LONG_PRESS_MS, DEFAULT_LONG_PRESS_MS);
    }

    public void setLongPressTimeMs(long ms) {
        prefs.edit().putLong(KEY_LONG_PRESS_MS, ms).apply();
    }

    public Set<String> getKnownHeadsetDescriptors() {
        Set<String> raw = prefs.getStringSet(KEY_HEADSET_DESCRIPTORS, Collections.emptySet());
        return raw != null ? new HashSet<>(raw) : new HashSet<>();
    }

    public Set<String> getBlockedPhoneDescriptors() {
        Set<String> raw = prefs.getStringSet(KEY_BLOCKED_PHONE_DESCRIPTORS, Collections.emptySet());
        return raw != null ? new HashSet<>(raw) : new HashSet<>();
    }

    public void registerCalibratedHeadset(String descriptor, String deviceName) {
        if (descriptor == null || descriptor.isEmpty()) {
            return;
        }
        Set<String> headsets = getKnownHeadsetDescriptors();
        headsets.add(descriptor);
        Set<String> blocked = getBlockedPhoneDescriptors();
        blocked.remove(descriptor);

        prefs.edit()
                .putStringSet(KEY_HEADSET_DESCRIPTORS, headsets)
                .putStringSet(KEY_BLOCKED_PHONE_DESCRIPTORS, blocked)
                .putString(KEY_DEVICE_LABELS_PREFIX + descriptor,
                        deviceName != null ? deviceName : "Headset")
                .apply();
    }

    public void registerBlockedPhoneDevice(String descriptor, String deviceName) {
        if (descriptor == null || descriptor.isEmpty()) {
            return;
        }
        Set<String> blocked = getBlockedPhoneDescriptors();
        blocked.add(descriptor);
        Set<String> headsets = getKnownHeadsetDescriptors();
        headsets.remove(descriptor);

        prefs.edit()
                .putStringSet(KEY_BLOCKED_PHONE_DESCRIPTORS, blocked)
                .putStringSet(KEY_HEADSET_DESCRIPTORS, headsets)
                .putString(KEY_DEVICE_LABELS_PREFIX + descriptor,
                        deviceName != null ? deviceName : "Phone Built-in")
                .apply();
    }

    public void clearCalibration() {
        prefs.edit()
                .remove(KEY_HEADSET_DESCRIPTORS)
                .remove(KEY_BLOCKED_PHONE_DESCRIPTORS)
                .apply();
    }

    public Map<String, String> getCalibratedDeviceLabels() {
        Map<String, String> labels = new HashMap<>();
        for (String desc : getKnownHeadsetDescriptors()) {
            labels.put(desc, prefs.getString(KEY_DEVICE_LABELS_PREFIX + desc, desc));
        }
        for (String desc : getBlockedPhoneDescriptors()) {
            labels.put(desc, prefs.getString(KEY_DEVICE_LABELS_PREFIX + desc, desc));
        }
        return labels;
    }

    public HeadphoneDeviceClassifier.Config buildClassifierConfig() {
        return new HeadphoneDeviceClassifier.Config(
                isRequireWiredConnection(),
                isPreserveDuringCalls(),
                isAllowSharedInternalVolumeDevice(),
                getKnownHeadsetDescriptors(),
                getBlockedPhoneDescriptors()
        );
    }

    public String buildShortSummary() {
        return "Play: 1× " + getAction(LogicalButton.PLAY_PAUSE, PressGesture.SINGLE).getLabel()
                + " • 2× " + labelOrOff(getAction(LogicalButton.PLAY_PAUSE, PressGesture.DOUBLE))
                + " • Hold " + labelOrOff(getAction(LogicalButton.PLAY_PAUSE, PressGesture.LONG))
                + "\nVol +: 1× " + getAction(LogicalButton.VOLUME_UP, PressGesture.SINGLE).getLabel()
                + " • Vol -: 1× " + getAction(LogicalButton.VOLUME_DOWN, PressGesture.SINGLE).getLabel();
    }

    private static String labelOrOff(ButtonAction action) {
        return action == ButtonAction.NONE ? "Off" : action.getLabel();
    }
}

