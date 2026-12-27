package com.pulsix.app;

import android.content.Context;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.List;

/**
 * Monitors wired (3.5mm & USB-C) and Bluetooth audio connections plus active phone call mode
 * using Android's AudioManager device APIs (works uniformly across all OEMs).
 */
public class WiredAudioMonitor {

    public interface ConnectionChangeListener {
        void onAudioConnectionsChanged(boolean wiredConnected);
    }

    private final AudioManager audioManager;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private AudioDeviceCallback registeredCallback;

    public WiredAudioMonitor(Context context) {
        this.audioManager = (AudioManager) context.getApplicationContext()
                .getSystemService(Context.AUDIO_SERVICE);
    }

    public boolean isWiredAudioConnected() {
        if (audioManager == null) {
            return false;
        }
        AudioDeviceInfo[] outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS);
        for (AudioDeviceInfo info : outputs) {
            if (isWiredType(info.getType())) {
                return true;
            }
        }
        AudioDeviceInfo[] inputs = audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS);
        for (AudioDeviceInfo info : inputs) {
            if (isWiredType(info.getType())) {
                return true;
            }
        }
        return false;
    }

    public boolean isBluetoothAudioConnected() {
        if (audioManager == null) {
            return false;
        }
        AudioDeviceInfo[] outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS);
        for (AudioDeviceInfo info : outputs) {
            if (isBluetoothType(info.getType())) {
                return true;
            }
        }
        return false;
    }

    public boolean isCallOrRingtoneActive() {
        if (audioManager == null) {
            return false;
        }
        int mode = audioManager.getMode();
        return mode == AudioManager.MODE_RINGTONE
                || mode == AudioManager.MODE_IN_CALL
                || mode == AudioManager.MODE_IN_COMMUNICATION;
    }

    public String describeConnectedWiredDevices() {
        if (audioManager == null) {
            return "Audio service unavailable";
        }
        List<String> labels = new ArrayList<>();
        AudioDeviceInfo[] outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS);
        for (AudioDeviceInfo info : outputs) {
            if (isWiredType(info.getType())) {
                String typeLabel = formatDeviceType(info.getType());
                CharSequence productName = info.getProductName();
                String name = productName != null ? productName.toString().trim() : "";
                if (!name.isEmpty()) {
                    labels.add(typeLabel + " (" + name + ")");
                } else {
                    labels.add(typeLabel);
                }
            }
        }
        if (labels.isEmpty()) {
            return "No wired headphones connected";
        }
        return String.join(", ", labels);
    }

    public List<String> getAllConnectedAudioDescriptions() {
        List<String> list = new ArrayList<>();
        if (audioManager == null) {
            return list;
        }
        AudioDeviceInfo[] outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS);
        for (AudioDeviceInfo info : outputs) {
            CharSequence productName = info.getProductName();
            String name = productName != null ? productName.toString().trim() : "";
            list.add(formatDeviceType(info.getType()) + (name.isEmpty() ? "" : " - " + name));
        }
        return list;
    }

    public void startMonitoring(ConnectionChangeListener listener) {
        if (audioManager == null || listener == null) {
            return;
        }
        stopMonitoring();
        registeredCallback = new AudioDeviceCallback() {
            @Override
            public void onAudioDevicesAdded(AudioDeviceInfo[] addedDevices) {
                listener.onAudioConnectionsChanged(isWiredAudioConnected());
            }

            @Override
            public void onAudioDevicesRemoved(AudioDeviceInfo[] removedDevices) {
                listener.onAudioConnectionsChanged(isWiredAudioConnected());
            }
        };
        audioManager.registerAudioDeviceCallback(registeredCallback, handler);
    }

    public void stopMonitoring() {
        if (audioManager != null && registeredCallback != null) {
            audioManager.unregisterAudioDeviceCallback(registeredCallback);
            registeredCallback = null;
        }
    }

    public static boolean isWiredType(int type) {
        return type == AudioDeviceInfo.TYPE_WIRED_HEADSET
                || type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES
                || type == AudioDeviceInfo.TYPE_USB_HEADSET
                || type == AudioDeviceInfo.TYPE_USB_DEVICE
                || type == AudioDeviceInfo.TYPE_LINE_ANALOG;
    }

    public static boolean isBluetoothType(int type) {
        if (type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                || type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                || type == AudioDeviceInfo.TYPE_HEARING_AID) {
            return true;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return type == AudioDeviceInfo.TYPE_BLE_HEADSET
                    || type == AudioDeviceInfo.TYPE_BLE_SPEAKER;
        }
        return false;
    }

    private static String formatDeviceType(int type) {
        switch (type) {
            case AudioDeviceInfo.TYPE_WIRED_HEADSET:
                return "3.5mm Wired Headset (Mic + Buttons)";
            case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:
                return "3.5mm Wired Headphones";
            case AudioDeviceInfo.TYPE_USB_HEADSET:
                return "USB-C Wired Headset";
            case AudioDeviceInfo.TYPE_USB_DEVICE:
                return "USB-C Audio / DAC";
            case AudioDeviceInfo.TYPE_LINE_ANALOG:
                return "Analog Line Audio";
            case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:
                return "Bluetooth Media";
            case AudioDeviceInfo.TYPE_BLUETOOTH_SCO:
                return "Bluetooth Call";
            case AudioDeviceInfo.TYPE_BUILTIN_SPEAKER:
                return "Phone Speaker";
            case AudioDeviceInfo.TYPE_BUILTIN_EARPIECE:
                return "Phone Earpiece";
            default:
                return "Audio Device #" + type;
        }
    }
}

