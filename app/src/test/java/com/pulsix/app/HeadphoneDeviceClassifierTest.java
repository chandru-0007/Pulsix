package com.pulsix.app;

import android.view.InputDevice;
import android.view.KeyEvent;

import org.junit.Test;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class HeadphoneDeviceClassifierTest {

    private static HeadphoneDeviceClassifier.Config defaultConfig() {
        return new HeadphoneDeviceClassifier.Config(
                true,
                true,
                false,
                Collections.emptySet(),
                Collections.emptySet()
        );
    }

    private static InputDeviceSnapshot snap(
            int id,
            String name,
            String descriptor,
            boolean external,
            int keyboardType,
            boolean hasHook,
            boolean hasPlayPause,
            boolean hasPower
    ) {
        return new InputDeviceSnapshot(
                id,
                name,
                descriptor,
                external,
                false,
                0,
                0,
                InputDevice.SOURCE_KEYBOARD,
                keyboardType,
                hasHook,
                hasPlayPause,
                hasPower
        );
    }

    @Test
    public void phoneSideVolumeButtonsStayNormalEvenWhenWiredHeadphonesPluggedIn() {
        InputDeviceSnapshot gpioKeys = snap(
                2, "gpio-keys", "desc-gpio", false,
                InputDevice.KEYBOARD_TYPE_NON_ALPHABETIC, false, false, true
        );
        InputDeviceSnapshot qpnpPon = snap(
                3, "qpnp_pon", "desc-qpnp", false,
                InputDevice.KEYBOARD_TYPE_NON_ALPHABETIC, false, false, true
        );
        InputDeviceSnapshot secKey = snap(
                4, "sec_key", "desc-seckey", false,
                InputDevice.KEYBOARD_TYPE_NON_ALPHABETIC, false, false, false
        );

        assertFalse(HeadphoneDeviceClassifier.classify(
                gpioKeys, KeyEvent.KEYCODE_VOLUME_UP, true, false, false, defaultConfig()
        ).shouldHandleAsHeadphone());

        assertFalse(HeadphoneDeviceClassifier.classify(
                qpnpPon, KeyEvent.KEYCODE_VOLUME_DOWN, true, false, false, defaultConfig()
        ).shouldHandleAsHeadphone());

        assertFalse(HeadphoneDeviceClassifier.classify(
                secKey, KeyEvent.KEYCODE_VOLUME_UP, true, false, false, defaultConfig()
        ).shouldHandleAsHeadphone());
    }

    @Test
    public void analog35mmJackWorksEvenWhenKernelMarksIsExternalFalse() {
        InputDeviceSnapshot qualcommJack = snap(
                7, "bengal-idp-snd-card Button Jack", "desc-qcom-jack", false,
                InputDevice.KEYBOARD_TYPE_NON_ALPHABETIC, true, false, false
        );
        InputDeviceSnapshot samsungJack = snap(
                8, "sec_jack", "desc-sec-jack", false,
                InputDevice.KEYBOARD_TYPE_NON_ALPHABETIC, true, false, false
        );
        InputDeviceSnapshot mediatekAccdet = snap(
                9, "ACCDET", "desc-mtk-accdet", false,
                InputDevice.KEYBOARD_TYPE_NON_ALPHABETIC, true, false, false
        );

        for (InputDeviceSnapshot jack : new InputDeviceSnapshot[]{qualcommJack, samsungJack, mediatekAccdet}) {
            assertTrue(HeadphoneDeviceClassifier.classify(
                    jack, KeyEvent.KEYCODE_VOLUME_UP, true, false, false, defaultConfig()
            ).shouldHandleAsHeadphone());
            assertTrue(HeadphoneDeviceClassifier.classify(
                    jack, KeyEvent.KEYCODE_VOLUME_DOWN, true, false, false, defaultConfig()
            ).shouldHandleAsHeadphone());
            assertTrue(HeadphoneDeviceClassifier.classify(
                    jack, KeyEvent.KEYCODE_HEADSETHOOK, true, false, false, defaultConfig()
            ).shouldHandleAsHeadphone());
        }
    }

    @Test
    public void usbCDacHeadphonesAreAccepted() {
        InputDeviceSnapshot usbC = snap(
                14, "Apple USB-C to 3.5mm Headphone Jack Adapter", "desc-usbc", true,
                InputDevice.KEYBOARD_TYPE_NON_ALPHABETIC, false, true, false
        );
        InputDeviceSnapshot genericUsbDac = snap(
                15, "CX31993 HiFi Audio", "desc-cx", true,
                InputDevice.KEYBOARD_TYPE_NON_ALPHABETIC, false, false, false
        );

        assertTrue(HeadphoneDeviceClassifier.classify(
                usbC, KeyEvent.KEYCODE_VOLUME_UP, true, false, false, defaultConfig()
        ).shouldHandleAsHeadphone());
        assertTrue(HeadphoneDeviceClassifier.classify(
                usbC, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, true, false, false, defaultConfig()
        ).shouldHandleAsHeadphone());
        assertTrue(HeadphoneDeviceClassifier.classify(
                genericUsbDac, KeyEvent.KEYCODE_VOLUME_DOWN, true, false, false, defaultConfig()
        ).shouldHandleAsHeadphone());
    }

    @Test
    public void unpluggedWiredHeadphonesIgnoreAllButtons() {
        InputDeviceSnapshot jack = snap(
                7, "msm-snd-card Button Jack", "desc-qcom-jack", false,
                InputDevice.KEYBOARD_TYPE_NON_ALPHABETIC, true, false, false
        );
        HeadphoneDeviceClassifier.ClassificationResult result = HeadphoneDeviceClassifier.classify(
                jack, KeyEvent.KEYCODE_VOLUME_UP, false, false, false, defaultConfig()
        );
        assertEquals(HeadphoneDeviceClassifier.Decision.IGNORE_NO_WIRED_HEADPHONE, result.decision);
    }

    @Test
    public void activePhoneCallPreservesNormalButtons() {
        InputDeviceSnapshot jack = snap(
                7, "msm-snd-card Button Jack", "desc-qcom-jack", false,
                InputDevice.KEYBOARD_TYPE_NON_ALPHABETIC, true, false, false
        );
        HeadphoneDeviceClassifier.ClassificationResult result = HeadphoneDeviceClassifier.classify(
                jack, KeyEvent.KEYCODE_HEADSETHOOK, true, false, true, defaultConfig()
        );
        assertEquals(HeadphoneDeviceClassifier.Decision.IGNORE_CALL_ACTIVE, result.decision);
    }

    @Test
    public void bluetoothAndQwertyKeyboardsAreIgnoredInWiredMode() {
        InputDeviceSnapshot bt = snap(
                19, "Galaxy Buds2 (AVRCP)", "desc-bt", true,
                InputDevice.KEYBOARD_TYPE_NON_ALPHABETIC, false, true, false
        );
        InputDeviceSnapshot keyboard = snap(
                20, "Keychron K2", "desc-kb", true,
                InputDevice.KEYBOARD_TYPE_ALPHABETIC, false, false, false
        );

        assertEquals(
                HeadphoneDeviceClassifier.Decision.IGNORE_BLUETOOTH,
                HeadphoneDeviceClassifier.classify(
                        bt, KeyEvent.KEYCODE_VOLUME_UP, true, true, false, defaultConfig()
                ).decision
        );
        assertEquals(
                HeadphoneDeviceClassifier.Decision.IGNORE_FULL_KEYBOARD,
                HeadphoneDeviceClassifier.classify(
                        keyboard, KeyEvent.KEYCODE_VOLUME_UP, true, false, false, defaultConfig()
                ).decision
        );
    }

    @Test
    public void calibrationWhitelistAndBlacklistOverrideHeuristics() {
        InputDeviceSnapshot unusualJack = snap(
                22, "oem_custom_input_4", "desc-oem-4", false,
                InputDevice.KEYBOARD_TYPE_NON_ALPHABETIC, false, false, false
        );

        // Unverified by default -> safe pass-through
        assertEquals(
                HeadphoneDeviceClassifier.Decision.IGNORE_PHONE_BUILTIN,
                HeadphoneDeviceClassifier.classify(
                        unusualJack, KeyEvent.KEYCODE_VOLUME_UP, true, false, false, defaultConfig()
                ).decision
        );

        // Calibrated as headphone -> accepted
        Set<String> known = new HashSet<>();
        known.add("desc-oem-4");
        HeadphoneDeviceClassifier.Config calibrated = new HeadphoneDeviceClassifier.Config(
                true, true, false, known, Collections.emptySet()
        );
        assertTrue(HeadphoneDeviceClassifier.classify(
                unusualJack, KeyEvent.KEYCODE_VOLUME_UP, true, false, false, calibrated
        ).shouldHandleAsHeadphone());

        // Explicitly marked as phone's built-in -> always blocked even if name says Button Jack
        InputDeviceSnapshot jack = snap(
                7, "msm-snd-card Button Jack", "desc-blocked", false,
                InputDevice.KEYBOARD_TYPE_NON_ALPHABETIC, true, false, false
        );
        Set<String> blocked = new HashSet<>();
        blocked.add("desc-blocked");
        HeadphoneDeviceClassifier.Config locked = new HeadphoneDeviceClassifier.Config(
                true, true, true, known, blocked
        );
        assertEquals(
                HeadphoneDeviceClassifier.Decision.IGNORE_PHONE_BUILTIN,
                HeadphoneDeviceClassifier.classify(
                        jack, KeyEvent.KEYCODE_VOLUME_UP, true, false, false, locked
                ).decision
        );
    }

    @Test
    public void virtualAndNullDevicesAreRejected() {
        InputDeviceSnapshot virtualDev = new InputDeviceSnapshot(
                -1, "Virtual", "", false, true, 0, 0,
                InputDevice.SOURCE_KEYBOARD, InputDevice.KEYBOARD_TYPE_NON_ALPHABETIC,
                false, false, false
        );

        assertEquals(
                HeadphoneDeviceClassifier.Decision.IGNORE_VIRTUAL_OR_UNKNOWN,
                HeadphoneDeviceClassifier.classify(
                        null, KeyEvent.KEYCODE_VOLUME_UP, true, false, false, defaultConfig()
                ).decision
        );
        assertEquals(
                HeadphoneDeviceClassifier.Decision.IGNORE_VIRTUAL_OR_UNKNOWN,
                HeadphoneDeviceClassifier.classify(
                        virtualDev, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, true, false, false, defaultConfig()
                ).decision
        );
    }
}

