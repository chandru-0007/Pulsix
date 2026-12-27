package com.pulsix.app;

import android.view.KeyEvent;

import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Classifies incoming hardware KeyEvents to distinguish wired headphone buttons from
 * built-in phone buttons (volume rockers/power keys), Bluetooth devices, and virtual keys
 * across different phone OEMs and wired headphone types (3.5mm TRRS and USB-C DACs).
 */
public final class HeadphoneDeviceClassifier {

    public enum Decision {
        ACCEPT_HEADPHONE,
        IGNORE_UNSUPPORTED_KEY,
        IGNORE_CALL_ACTIVE,
        IGNORE_VIRTUAL_OR_UNKNOWN,
        IGNORE_NO_WIRED_HEADPHONE,
        IGNORE_PHONE_BUILTIN,
        IGNORE_BLUETOOTH,
        IGNORE_FULL_KEYBOARD
    }

    public static final class ClassificationResult {
        public final Decision decision;
        public final LogicalButton button;
        public final String reason;

        public ClassificationResult(Decision decision, LogicalButton button, String reason) {
            this.decision = decision;
            this.button = button;
            this.reason = reason;
        }

        public boolean shouldHandleAsHeadphone() {
            return decision == Decision.ACCEPT_HEADPHONE;
        }
    }

    public static final class Config {
        public final boolean requireWiredConnection;
        public final boolean preserveDuringCalls;
        public final boolean allowSharedInternalVolumeDevice;
        public final Set<String> knownHeadsetDescriptors;
        public final Set<String> blockedPhoneDescriptors;

        public Config(
                boolean requireWiredConnection,
                boolean preserveDuringCalls,
                boolean allowSharedInternalVolumeDevice,
                Set<String> knownHeadsetDescriptors,
                Set<String> blockedPhoneDescriptors
        ) {
            this.requireWiredConnection = requireWiredConnection;
            this.preserveDuringCalls = preserveDuringCalls;
            this.allowSharedInternalVolumeDevice = allowSharedInternalVolumeDevice;
            this.knownHeadsetDescriptors = knownHeadsetDescriptors != null
                    ? new HashSet<>(knownHeadsetDescriptors)
                    : Collections.emptySet();
            this.blockedPhoneDescriptors = blockedPhoneDescriptors != null
                    ? new HashSet<>(blockedPhoneDescriptors)
                    : Collections.emptySet();
        }
    }

    private static final String[] WIRED_HEADSET_NAME_HINTS = {
            "button jack",
            "button_jack",
            "headset",
            "headphone",
            "earphone",
            "earpiece",
            "accdet",
            "sec_jack",
            "sec-jack",
            "hs_jack",
            "hs-jack",
            "audio_jack",
            "audio-jack",
            "snd-card",
            "snd_card",
            "wcd",
            "codec",
            "jack",
            "hook",
            "usb audio",
            "usb-c",
            "type-c",
            "typec",
            "usbc",
            "dac",
            "consumer control",
            "hid audio"
    };

    private static final String[] PHONE_BUILTIN_DRIVER_HINTS = {
            "gpio-keys",
            "gpio_keys",
            "qpnp_pon",
            "qpnp-pon",
            "pm8941",
            "pm8xxx",
            "pmic_pwrkey",
            "pmic-pwrkey",
            "pmic_key",
            "pmic-key",
            "pwrkey",
            "sec_key",
            "sec-key",
            "s2mps",
            "volume-key",
            "volume_key",
            "matrix-keypad",
            "matrix_keypad",
            "mtk-kpd",
            "mtk_kpd",
            "sc27xx",
            "sprd-key",
            "hisi_powerkey",
            "fingerprint",
            "goodix",
            "synaptics",
            "touchscreen"
    };

    private static final String[] BLUETOOTH_NAME_HINTS = {
            "avrcp",
            "bluetooth",
            "a2dp",
            "handsfree",
            "airpods",
            "galaxy buds",
            "pixel buds",
            "earbuds",
            "tws",
            "ble "
    };

    private HeadphoneDeviceClassifier() {
    }

    public static ClassificationResult classify(
            InputDeviceSnapshot device,
            int keyCode,
            boolean wiredAudioConnected,
            boolean bluetoothAudioConnected,
            boolean callOrRingtoneActive,
            Config config
    ) {
        LogicalButton button = LogicalButton.fromKeyCode(keyCode);
        if (button == null) {
            return new ClassificationResult(
                    Decision.IGNORE_UNSUPPORTED_KEY,
                    null,
                    "Unsupported keycode " + keyCode
            );
        }

        if (config.preserveDuringCalls && callOrRingtoneActive) {
            return new ClassificationResult(
                    Decision.IGNORE_CALL_ACTIVE,
                    button,
                    "Call or ringtone active — preserving phone call controls"
            );
        }

        if (device == null || device.virtualDevice || device.id < 0) {
            return new ClassificationResult(
                    Decision.IGNORE_VIRTUAL_OR_UNKNOWN,
                    button,
                    "Ignoring null or virtual input device"
            );
        }

        if (!device.descriptor.isEmpty()
                && config.blockedPhoneDescriptors.contains(device.descriptor)) {
            return new ClassificationResult(
                    Decision.IGNORE_PHONE_BUILTIN,
                    button,
                    "Device explicitly marked as phone's built-in button: " + device.name
            );
        }

        if (config.requireWiredConnection && !wiredAudioConnected) {
            return new ClassificationResult(
                    Decision.IGNORE_NO_WIRED_HEADPHONE,
                    button,
                    "No wired headphone connected"
            );
        }

        if (!device.descriptor.isEmpty()
                && config.knownHeadsetDescriptors.contains(device.descriptor)) {
            return new ClassificationResult(
                    Decision.ACCEPT_HEADPHONE,
                    button,
                    "Matched calibrated wired headphone: " + device.name
            );
        }

        if (device.isAlphabeticKeyboard()) {
            return new ClassificationResult(
                    Decision.IGNORE_FULL_KEYBOARD,
                    button,
                    "Ignoring full alphabetic keyboard: " + device.name
            );
        }

        String lowerName = device.name.toLowerCase(Locale.ROOT);

        if (config.requireWiredConnection && isBluetoothDeviceName(lowerName)) {
            return new ClassificationResult(
                    Decision.IGNORE_BLUETOOTH,
                    button,
                    "Ignoring Bluetooth input device in Wired Only mode: " + device.name
            );
        }

        boolean headsetNameMatch = isWiredHeadsetName(lowerName);
        boolean builtInDriverMatch = !headsetNameMatch && isBuiltInPhoneDriverName(lowerName);
        boolean internalPowerKeypad = !device.external
                && device.hasPowerKey
                && !device.hasHeadsetHookKey
                && !device.hasMediaPlayPauseKey;

        if (builtInDriverMatch || internalPowerKeypad) {
            if (button.isVolumeKeyButton()
                    && config.allowSharedInternalVolumeDevice
                    && wiredAudioConnected) {
                return new ClassificationResult(
                        Decision.ACCEPT_HEADPHONE,
                        button,
                        "Shared internal volume driver allowed while wired headphone connected: "
                                + device.name
                );
            }
            return new ClassificationResult(
                    Decision.IGNORE_PHONE_BUILTIN,
                    button,
                    "Built-in phone button device protected: " + device.name
            );
        }

        if (!button.isVolumeKeyButton()) {
            // Media/Hook keys (HEADSETHOOK, MEDIA_PLAY_PAUSE, MEDIA_NEXT, MEDIA_PREVIOUS)
            // do not conflict with phone chassis volume rockers.
            if (config.requireWiredConnection
                    && bluetoothAudioConnected
                    && !wiredAudioConnected) {
                return new ClassificationResult(
                        Decision.IGNORE_NO_WIRED_HEADPHONE,
                        button,
                        "Only Bluetooth audio connected"
                );
            }
            return new ClassificationResult(
                    Decision.ACCEPT_HEADPHONE,
                    button,
                    "Accepted wired headset media key from: " + device.name
            );
        }

        // Volume keys require positive wired headset identification so we NEVER hijack
        // the phone's own side Volume Up / Volume Down buttons on unfamiliar OEMs.
        if (device.hasHeadsetHookKey || device.hasMediaPlayPauseKey) {
            return new ClassificationResult(
                    Decision.ACCEPT_HEADPHONE,
                    button,
                    "Headset volume key verified by media/hook capability: " + device.name
            );
        }

        if (headsetNameMatch) {
            return new ClassificationResult(
                    Decision.ACCEPT_HEADPHONE,
                    button,
                    "Headset volume key verified by jack/audio device name: " + device.name
            );
        }

        if (device.external && !device.hasPowerKey) {
            return new ClassificationResult(
                    Decision.ACCEPT_HEADPHONE,
                    button,
                    "External USB/wired audio volume key verified: " + device.name
            );
        }

        if (config.allowSharedInternalVolumeDevice && wiredAudioConnected) {
            return new ClassificationResult(
                    Decision.ACCEPT_HEADPHONE,
                    button,
                    "Internal volume key accepted via shared-chip fallback: " + device.name
            );
        }

        return new ClassificationResult(
                Decision.IGNORE_PHONE_BUILTIN,
                button,
                "Unverified internal volume device kept normal (use Calibrate if this is your headphone): "
                        + device.name
        );
    }

    public static boolean isWiredHeadsetName(String lowerName) {
        if (lowerName == null) {
            return false;
        }
        if (lowerName.contains("fingerprint") || lowerName.contains("touchscreen")) {
            return false;
        }
        for (String hint : WIRED_HEADSET_NAME_HINTS) {
            if (lowerName.contains(hint)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isBuiltInPhoneDriverName(String lowerName) {
        if (lowerName == null) {
            return false;
        }
        for (String hint : PHONE_BUILTIN_DRIVER_HINTS) {
            if (lowerName.contains(hint)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isBluetoothDeviceName(String lowerName) {
        if (lowerName == null) {
            return false;
        }
        for (String hint : BLUETOOTH_NAME_HINTS) {
            if (lowerName.contains(hint)) {
                return true;
            }
        }
        return lowerName.startsWith("bt_")
                || lowerName.startsWith("bt ")
                || lowerName.endsWith(" bt")
                || lowerName.contains("_bt");
    }

    public static String describeKeyCode(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_HEADSETHOOK:
                return "HEADSET HOOK (79)";
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                return "PLAY / PAUSE (85)";
            case KeyEvent.KEYCODE_MEDIA_PLAY:
                return "MEDIA PLAY (126)";
            case KeyEvent.KEYCODE_MEDIA_PAUSE:
                return "MEDIA PAUSE (127)";
            case KeyEvent.KEYCODE_VOLUME_UP:
                return "VOLUME UP (24)";
            case KeyEvent.KEYCODE_VOLUME_DOWN:
                return "VOLUME DOWN (25)";
            case KeyEvent.KEYCODE_MEDIA_NEXT:
                return "MEDIA NEXT (87)";
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
                return "MEDIA PREVIOUS (88)";
            default:
                return "KEY_" + keyCode;
        }
    }
}

