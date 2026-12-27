package com.pulsix.app;

import android.view.InputDevice;
import android.view.KeyEvent;

/**
 * Immutable snapshot of an Android InputDevice so device classification logic can be
 * verified thoroughly in unit tests without needing physical hardware.
 */
public final class InputDeviceSnapshot {

    public final int id;
    public final String name;
    public final String descriptor;
    public final boolean external;
    public final boolean virtualDevice;
    public final int vendorId;
    public final int productId;
    public final int sources;
    public final int keyboardType;
    public final boolean hasHeadsetHookKey;
    public final boolean hasMediaPlayPauseKey;
    public final boolean hasPowerKey;

    public InputDeviceSnapshot(
            int id,
            String name,
            String descriptor,
            boolean external,
            boolean virtualDevice,
            int vendorId,
            int productId,
            int sources,
            int keyboardType,
            boolean hasHeadsetHookKey,
            boolean hasMediaPlayPauseKey,
            boolean hasPowerKey
    ) {
        this.id = id;
        this.name = name != null ? name : "Unknown";
        this.descriptor = descriptor != null ? descriptor : "";
        this.external = external;
        this.virtualDevice = virtualDevice;
        this.vendorId = vendorId;
        this.productId = productId;
        this.sources = sources;
        this.keyboardType = keyboardType;
        this.hasHeadsetHookKey = hasHeadsetHookKey;
        this.hasMediaPlayPauseKey = hasMediaPlayPauseKey;
        this.hasPowerKey = hasPowerKey;
    }

    public static InputDeviceSnapshot from(InputDevice device) {
        if (device == null) {
            return null;
        }

        boolean[] keyCapabilities;
        try {
            keyCapabilities = device.hasKeys(
                    KeyEvent.KEYCODE_HEADSETHOOK,
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                    KeyEvent.KEYCODE_POWER
            );
        } catch (Exception e) {
            keyCapabilities = new boolean[]{false, false, false};
        }

        boolean hasHook = keyCapabilities.length > 0 && keyCapabilities[0];
        boolean hasPlayPause = keyCapabilities.length > 1 && keyCapabilities[1];
        boolean hasPower = keyCapabilities.length > 2 && keyCapabilities[2];

        return new InputDeviceSnapshot(
                device.getId(),
                device.getName(),
                device.getDescriptor(),
                device.isExternal(),
                device.isVirtual(),
                device.getVendorId(),
                device.getProductId(),
                device.getSources(),
                device.getKeyboardType(),
                hasHook,
                hasPlayPause,
                hasPower
        );
    }

    public boolean isAlphabeticKeyboard() {
        return keyboardType == InputDevice.KEYBOARD_TYPE_ALPHABETIC;
    }
}

