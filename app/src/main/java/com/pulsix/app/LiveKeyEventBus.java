package com.pulsix.app;

import android.os.Handler;
import android.os.Looper;

/**
 * In-process event bridge between PulsixAccessibilityService and ConfigureActivity so live
 * button tests and 1-tap headphone calibration work smoothly even when the accessibility
 * service is actively intercepting key events.
 */
public final class LiveKeyEventBus {

    public enum CalibrationMode {
        NONE,
        CAPTURE_HEADPHONE,
        CAPTURE_PHONE_BUILTIN
    }

    public static final class InspectionEvent {
        public final int keyCode;
        public final InputDeviceSnapshot device;
        public final HeadphoneDeviceClassifier.ClassificationResult classification;
        public final PressGesture triggeredGesture;
        public final ButtonAction triggeredAction;
        public final boolean actionSucceeded;

        public InspectionEvent(
                int keyCode,
                InputDeviceSnapshot device,
                HeadphoneDeviceClassifier.ClassificationResult classification,
                PressGesture triggeredGesture,
                ButtonAction triggeredAction,
                boolean actionSucceeded
        ) {
            this.keyCode = keyCode;
            this.device = device;
            this.classification = classification;
            this.triggeredGesture = triggeredGesture;
            this.triggeredAction = triggeredAction;
            this.actionSucceeded = actionSucceeded;
        }
    }

    public interface Listener {
        void onKeyInspected(InspectionEvent event);
        void onCalibrationCaptured(CalibrationMode mode, InputDeviceSnapshot device, int keyCode);
    }

    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static volatile Listener activeListener;
    private static volatile CalibrationMode calibrationMode = CalibrationMode.NONE;

    private LiveKeyEventBus() {
    }

    public static void setListener(Listener listener) {
        activeListener = listener;
        if (listener == null) {
            calibrationMode = CalibrationMode.NONE;
        }
    }

    public static void setCalibrationMode(CalibrationMode mode) {
        calibrationMode = mode != null ? mode : CalibrationMode.NONE;
    }

    public static CalibrationMode getCalibrationMode() {
        return calibrationMode;
    }

    public static boolean isCapturingForCalibration() {
        return activeListener != null && calibrationMode != CalibrationMode.NONE;
    }

    public static void notifyCalibrationCaptured(
            CalibrationMode mode,
            InputDeviceSnapshot device,
            int keyCode
    ) {
        Listener listener = activeListener;
        if (listener == null) {
            return;
        }
        calibrationMode = CalibrationMode.NONE;
        MAIN_HANDLER.post(() -> listener.onCalibrationCaptured(mode, device, keyCode));
    }

    public static void notifyInspection(InspectionEvent event) {
        Listener listener = activeListener;
        if (listener == null || event == null) {
            return;
        }
        MAIN_HANDLER.post(() -> listener.onKeyInspected(event));
    }
}

