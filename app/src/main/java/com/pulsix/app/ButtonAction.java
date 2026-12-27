package com.pulsix.app;

import java.util.ArrayList;
import java.util.List;

/**
 * Actions that can be assigned to any wired headphone button gesture.
 */
public enum ButtonAction {
    NONE("none", "Off (Not Assigned)", false, true),
    SYSTEM_DEFAULT("system_default", "Normal / Phone Default", true, false),
    DO_NOTHING("do_nothing", "Do Nothing (Block Button)", true, true),

    PLAY_PAUSE("play_pause", "Play / Pause", true, true),
    NEXT_TRACK("next_track", "Next Track", true, true),
    PREVIOUS_TRACK("previous_track", "Previous Track", true, true),
    RESTART_TRACK("restart_track", "Restart Current Song", true, true),
    FAST_FORWARD("fast_forward", "Fast Forward (+10s)", true, true),
    REWIND("rewind", "Rewind (-10s)", true, true),
    STOP_PLAYBACK("stop_playback", "Stop Playback", true, true),
    TOGGLE_REPEAT("toggle_repeat", "Toggle Repeat Mode", true, true),
    TOGGLE_SHUFFLE("toggle_shuffle", "Toggle Shuffle", true, true),

    VOLUME_UP("volume_up", "Volume Up", true, true),
    VOLUME_DOWN("volume_down", "Volume Down", true, true),
    MUTE_MEDIA("mute_media", "Mute / Unmute Media", true, true),

    VOICE_ASSISTANT("voice_assistant", "Open Voice Assistant", true, true),
    TOGGLE_TORCH("toggle_torch", "Toggle Flashlight", true, true),
    TAKE_SCREENSHOT("take_screenshot", "Take Screenshot", true, true),
    LAUNCH_APP("launch_app", "Launch Selected App", true, true),

    GLOBAL_BACK("global_back", "System Back", true, true),
    GLOBAL_HOME("global_home", "System Home", true, true),
    GLOBAL_NOTIFICATIONS("global_notifications", "Open Notifications", true, true);

    private final String id;
    private final String label;
    private final boolean availableForSinglePress;
    private final boolean availableForSecondaryGesture;

    ButtonAction(
            String id,
            String label,
            boolean availableForSinglePress,
            boolean availableForSecondaryGesture
    ) {
        this.id = id;
        this.label = label;
        this.availableForSinglePress = availableForSinglePress;
        this.availableForSecondaryGesture = availableForSecondaryGesture;
    }

    public String getId() {
        return id;
    }

    public String getLabel() {
        return label;
    }

    public boolean isAvailableForSinglePress() {
        return availableForSinglePress;
    }

    public boolean isAvailableForSecondaryGesture() {
        return availableForSecondaryGesture;
    }

    /**
     * Returns whether this action represents an active user override rather than
     * "no multi-tap/long gesture assigned".
     */
    public boolean isAssigned() {
        return this != NONE;
    }

    public static ButtonAction fromId(String id, ButtonAction fallback) {
        if (id == null) {
            return fallback;
        }
        for (ButtonAction action : values()) {
            if (action.id.equals(id)) {
                return action;
            }
        }
        return fallback;
    }

    public static List<ButtonAction> optionsFor(PressGesture gesture) {
        List<ButtonAction> options = new ArrayList<>();
        boolean isSingle = gesture == PressGesture.SINGLE;
        for (ButtonAction action : values()) {
            if (isSingle && action.availableForSinglePress) {
                options.add(action);
            } else if (!isSingle && action.availableForSecondaryGesture) {
                options.add(action);
            }
        }
        return options;
    }
}

