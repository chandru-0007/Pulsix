package com.pulsix.app;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.ComponentName;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.Log;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

/**
 * Global accessibility key filter that remaps wired headphone button gestures while leaving
 * the phone's built-in hardware volume/power buttons and phone call controls completely untouched.
 */
public class PulsixAccessibilityService extends AccessibilityService {

    private static final String TAG = "PulsixAccessibility";

    private final Handler handler = new Handler(Looper.getMainLooper());

    private PulsixSettings settings;
    private WiredAudioMonitor audioMonitor;
    private PulsixMediaController mediaController;
    private ActionExecutor actionExecutor;
    private ButtonGestureDetector gestureDetector;

    private InputDeviceSnapshot lastAcceptedSnapshot;
    private int lastAcceptedKeyCode = -1;

    public static boolean isServiceEnabled(Context context) {
        String enabledServices = Settings.Secure.getString(
                context.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        );
        if (TextUtils.isEmpty(enabledServices)) {
            return false;
        }
        ComponentName expected = new ComponentName(context, PulsixAccessibilityService.class);
        TextUtils.SimpleStringSplitter splitter = new TextUtils.SimpleStringSplitter(':');
        splitter.setString(enabledServices);
        while (splitter.hasNext()) {
            String componentString = splitter.next();
            ComponentName enabled = ComponentName.unflattenFromString(componentString);
            if (expected.equals(enabled)) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();

        AccessibilityServiceInfo info = getServiceInfo();
        if (info != null) {
            info.flags |= AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
            setServiceInfo(info);
        }

        settings = new PulsixSettings(this);
        audioMonitor = new WiredAudioMonitor(this);
        mediaController = new PulsixMediaController(this);
        actionExecutor = new ActionExecutor(this, this, mediaController);

        gestureDetector = new ButtonGestureDetector(
                new ButtonGestureDetector.Scheduler() {
                    @Override
                    public void postDelayed(Runnable task, long delayMs) {
                        handler.postDelayed(task, delayMs);
                    }

                    @Override
                    public void removeCallbacks(Runnable task) {
                        handler.removeCallbacks(task);
                    }
                },
                settings,
                (button, gesture, action) -> {
                    boolean ok = actionExecutor.execute(button, gesture, action, settings);
                    String msg = button.getDisplayName() + " [" + gesture.getLabel()
                            + "] -> " + action.getLabel() + " (ok=" + ok + ")";
                    log(msg);

                    LiveKeyEventBus.notifyInspection(new LiveKeyEventBus.InspectionEvent(
                            lastAcceptedKeyCode,
                            lastAcceptedSnapshot,
                            new HeadphoneDeviceClassifier.ClassificationResult(
                                    HeadphoneDeviceClassifier.Decision.ACCEPT_HEADPHONE,
                                    button,
                                    "Executed mapped gesture"
                            ),
                            gesture,
                            action,
                            ok
                    ));
                }
        );

        audioMonitor.startMonitoring(wiredConnected -> {
            if (!wiredConnected && gestureDetector != null) {
                gestureDetector.reset();
            }
            log("Audio device state changed | wiredConnected=" + wiredConnected
                    + " | " + audioMonitor.describeConnectedWiredDevices());
        });

        log("Pulsix Accessibility Service connected");
    }

    private void log(String message) {
        PulsixDiagnosticLog.add(this, message);
        Log.d(TAG, message);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Not used; Pulsix only monitors key events.
    }

    @Override
    public void onInterrupt() {
        if (gestureDetector != null) {
            gestureDetector.reset();
        }
    }

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        if (gestureDetector == null || settings == null || audioMonitor == null) {
            return false;
        }

        int keyCode = event.getKeyCode();
        LogicalButton logicalButton = LogicalButton.fromKeyCode(keyCode);
        if (logicalButton == null) {
            return false;
        }

        InputDevice rawDevice = InputDevice.getDevice(event.getDeviceId());
        InputDeviceSnapshot snapshot = InputDeviceSnapshot.from(rawDevice);

        // If user is in 1-tap calibration mode inside ConfigureActivity, capture non-virtual
        // physical hardware button presses cleanly without altering volume or skipping tracks.
        if (LiveKeyEventBus.isCapturingForCalibration()) {
            if (snapshot != null && !snapshot.virtualDevice && snapshot.id >= 0) {
                if (event.getAction() == KeyEvent.ACTION_UP) {
                    LiveKeyEventBus.CalibrationMode mode = LiveKeyEventBus.getCalibrationMode();
                    LiveKeyEventBus.notifyCalibrationCaptured(mode, snapshot, keyCode);
                }
                return true;
            }
            return false;
        }

        boolean wiredConnected = audioMonitor.isWiredAudioConnected();
        boolean btConnected = audioMonitor.isBluetoothAudioConnected();
        boolean callActive = audioMonitor.isCallOrRingtoneActive();

        HeadphoneDeviceClassifier.ClassificationResult result =
                HeadphoneDeviceClassifier.classify(
                        snapshot,
                        keyCode,
                        wiredConnected,
                        btConnected,
                        callActive,
                        settings.buildClassifierConfig()
                );

        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            String devName = snapshot != null ? snapshot.name : "null";
            boolean ext = snapshot != null && snapshot.external;
            boolean hookCap = snapshot != null && snapshot.hasHeadsetHookKey;
            log("KEY DOWN " + HeadphoneDeviceClassifier.describeKeyCode(keyCode)
                    + " | dev=" + devName
                    + " (id=" + event.getDeviceId() + ", ext=" + ext + ", hookCap=" + hookCap + ")"
                    + " | wired=" + wiredConnected
                    + " | decision=" + result.decision + " (" + result.reason + ")");
        }

        if (!result.shouldHandleAsHeadphone()) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                LiveKeyEventBus.notifyInspection(new LiveKeyEventBus.InspectionEvent(
                        keyCode,
                        snapshot,
                        result,
                        null,
                        null,
                        false
                ));
            }
            return false;
        }

        if (!gestureDetector.shouldIntercept(logicalButton)) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                LiveKeyEventBus.notifyInspection(new LiveKeyEventBus.InspectionEvent(
                        keyCode,
                        snapshot,
                        result,
                        PressGesture.SINGLE,
                        ButtonAction.SYSTEM_DEFAULT,
                        true
                ));
            }
            return false;
        }

        lastAcceptedSnapshot = snapshot;
        lastAcceptedKeyCode = keyCode;

        boolean canceled = (event.getFlags() & KeyEvent.FLAG_CANCELED) != 0;
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            return gestureDetector.onKeyDown(
                    logicalButton,
                    event.getRepeatCount() > 0,
                    canceled
            );
        } else if (event.getAction() == KeyEvent.ACTION_UP) {
            return gestureDetector.onKeyUp(logicalButton, canceled);
        }

        return true;
    }

    @Override
    public void onDestroy() {
        if (gestureDetector != null) {
            gestureDetector.reset();
        }
        if (audioMonitor != null) {
            audioMonitor.stopMonitoring();
        }
        if (actionExecutor != null) {
            actionExecutor.destroy();
        }
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
