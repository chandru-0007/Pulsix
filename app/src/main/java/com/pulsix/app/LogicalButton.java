package com.pulsix.app;

import android.view.KeyEvent;

/**
 * Physical wired headphone buttons mapped into logical groups across phones/headsets.
 */
public enum LogicalButton {
    PLAY_PAUSE("play", "Play / Pause Button", ButtonAction.PLAY_PAUSE),
    VOLUME_UP("vol_up", "Headphone Volume Up", ButtonAction.VOLUME_UP),
    VOLUME_DOWN("vol_down", "Headphone Volume Down", ButtonAction.VOLUME_DOWN),
    DEDICATED_NEXT("next", "Dedicated Next Button", ButtonAction.NEXT_TRACK),
    DEDICATED_PREVIOUS("prev", "Dedicated Previous Button", ButtonAction.PREVIOUS_TRACK);

    private final String prefPrefix;
    private final String displayName;
    private final ButtonAction naturalSingleAction;

    LogicalButton(String prefPrefix, String displayName, ButtonAction naturalSingleAction) {
        this.prefPrefix = prefPrefix;
        this.displayName = displayName;
        this.naturalSingleAction = naturalSingleAction;
    }

    public String getPrefPrefix() {
        return prefPrefix;
    }

    public String getDisplayName() {
        return displayName;
    }

    /**
     * Action to execute when the user selects SYSTEM_DEFAULT on single press after a
     * multi-tap / long-press hold had to intercept ACTION_DOWN.
     */
    public ButtonAction getNaturalSingleAction() {
        return naturalSingleAction;
    }

    public boolean isVolumeKeyButton() {
        return this == VOLUME_UP || this == VOLUME_DOWN;
    }

    public static LogicalButton fromKeyCode(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
            case KeyEvent.KEYCODE_HEADSETHOOK:
            case KeyEvent.KEYCODE_MEDIA_PLAY:
            case KeyEvent.KEYCODE_MEDIA_PAUSE:
                return PLAY_PAUSE;
            case KeyEvent.KEYCODE_VOLUME_UP:
                return VOLUME_UP;
            case KeyEvent.KEYCODE_VOLUME_DOWN:
                return VOLUME_DOWN;
            case KeyEvent.KEYCODE_MEDIA_NEXT:
                return DEDICATED_NEXT;
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
                return DEDICATED_PREVIOUS;
            default:
                return null;
        }
    }
}

