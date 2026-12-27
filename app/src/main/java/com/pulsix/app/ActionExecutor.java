package com.pulsix.app;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

/**
 * Executes any ButtonAction configured by the user without interfering with unrelated
 * system or phone hardware features.
 */
public class ActionExecutor {

    private static final String TAG = "PulsixActionExecutor";

    private final Context context;
    private final PulsixMediaController mediaController;
    private final AudioManager audioManager;
    private final CameraManager cameraManager;
    private final AccessibilityService accessibilityService;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private CameraManager.TorchCallback torchCallback;
    private String torchCameraId;
    private boolean torchOn = false;

    public ActionExecutor(
            Context context,
            AccessibilityService accessibilityService,
            PulsixMediaController mediaController
    ) {
        this.context = context.getApplicationContext();
        this.accessibilityService = accessibilityService;
        this.mediaController = mediaController;
        this.audioManager = (AudioManager) this.context.getSystemService(Context.AUDIO_SERVICE);
        this.cameraManager = (CameraManager) this.context.getSystemService(Context.CAMERA_SERVICE);
        initTorchTracking();
    }

    private void initTorchTracking() {
        if (cameraManager == null) {
            return;
        }
        try {
            for (String id : cameraManager.getCameraIdList()) {
                CameraCharacteristics chars = cameraManager.getCameraCharacteristics(id);
                Boolean hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                Integer lensFacing = chars.get(CameraCharacteristics.LENS_FACING);
                if (Boolean.TRUE.equals(hasFlash)) {
                    torchCameraId = id;
                    if (lensFacing != null && lensFacing == CameraCharacteristics.LENS_FACING_BACK) {
                        break;
                    }
                }
            }
            if (torchCameraId != null) {
                torchCallback = new CameraManager.TorchCallback() {
                    @Override
                    public void onTorchModeChanged(String cameraId, boolean enabled) {
                        if (cameraId.equals(torchCameraId)) {
                            torchOn = enabled;
                        }
                    }

                    @Override
                    public void onTorchModeUnavailable(String cameraId) {
                        if (cameraId.equals(torchCameraId)) {
                            torchOn = false;
                        }
                    }
                };
                cameraManager.registerTorchCallback(torchCallback, mainHandler);
            }
        } catch (Exception e) {
            Log.w(TAG, "Torch initialization unavailable", e);
        }
    }

    public void destroy() {
        if (cameraManager != null && torchCallback != null) {
            try {
                cameraManager.unregisterTorchCallback(torchCallback);
            } catch (Exception ignored) {
            }
            torchCallback = null;
        }
    }

    public boolean execute(
            LogicalButton button,
            PressGesture gesture,
            ButtonAction action,
            PulsixSettings settings
    ) {
        if (action == null || action == ButtonAction.NONE || action == ButtonAction.DO_NOTHING) {
            return true;
        }

        if (action == ButtonAction.SYSTEM_DEFAULT) {
            action = button.getNaturalSingleAction();
        }

        switch (action) {
            case PLAY_PAUSE:
                return mediaController.playPause();
            case NEXT_TRACK:
                return mediaController.next();
            case PREVIOUS_TRACK:
                return mediaController.previous();
            case RESTART_TRACK:
                return mediaController.restartCurrent();
            case FAST_FORWARD:
                return mediaController.fastForward();
            case REWIND:
                return mediaController.rewind();
            case STOP_PLAYBACK:
                return mediaController.stop();
            case TOGGLE_REPEAT:
                return mediaController.toggleRepeat();
            case TOGGLE_SHUFFLE:
                return mediaController.toggleShuffle();
            case VOLUME_UP:
                return adjustVolume(AudioManager.ADJUST_RAISE);
            case VOLUME_DOWN:
                return adjustVolume(AudioManager.ADJUST_LOWER);
            case MUTE_MEDIA:
                return muteMediaToggle();
            case VOICE_ASSISTANT:
                return openVoiceAssistant();
            case TOGGLE_TORCH:
                return toggleTorch();
            case TAKE_SCREENSHOT:
                return performGlobalAction(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT);
            case LAUNCH_APP:
                return launchConfiguredApp(settings.getLaunchPackage(button, gesture));
            case GLOBAL_BACK:
                return performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK);
            case GLOBAL_HOME:
                return performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME);
            case GLOBAL_NOTIFICATIONS:
                return performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS);
            default:
                return false;
        }
    }

    private boolean adjustVolume(int direction) {
        if (audioManager == null) {
            return false;
        }
        audioManager.adjustSuggestedStreamVolume(
                direction,
                AudioManager.STREAM_MUSIC,
                AudioManager.FLAG_SHOW_UI
        );
        return true;
    }

    private boolean muteMediaToggle() {
        if (audioManager == null) {
            return false;
        }
        audioManager.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                AudioManager.ADJUST_TOGGLE_MUTE,
                AudioManager.FLAG_SHOW_UI
        );
        return true;
    }

    private boolean openVoiceAssistant() {
        try {
            Intent intent = new Intent(Intent.ACTION_VOICE_COMMAND);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return true;
        } catch (Exception e) {
            Log.w(TAG, "No voice assistant activity found", e);
            return false;
        }
    }

    private boolean toggleTorch() {
        if (cameraManager == null || torchCameraId == null) {
            return false;
        }
        try {
            boolean nextState = !torchOn;
            cameraManager.setTorchMode(torchCameraId, nextState);
            torchOn = nextState;
            return true;
        } catch (Exception e) {
            Log.w(TAG, "Unable to toggle torch", e);
            return false;
        }
    }

    private boolean performGlobalAction(int globalAction) {
        if (accessibilityService == null) {
            return false;
        }
        return accessibilityService.performGlobalAction(globalAction);
    }

    private boolean launchConfiguredApp(String packageName) {
        if (packageName == null || packageName.isEmpty()) {
            return false;
        }
        try {
            PackageManager pm = context.getPackageManager();
            Intent launch = pm.getLaunchIntentForPackage(packageName);
            if (launch == null) {
                return false;
            }
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(launch);
            return true;
        } catch (Exception e) {
            Log.w(TAG, "Failed to launch app: " + packageName, e);
            return false;
        }
    }
}

