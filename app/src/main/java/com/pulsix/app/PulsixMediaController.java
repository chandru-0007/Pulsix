package com.pulsix.app;

import android.content.ComponentName;
import android.content.Context;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.SystemClock;
import android.support.v4.media.session.MediaControllerCompat;
import android.support.v4.media.session.MediaSessionCompat;
import android.support.v4.media.session.PlaybackStateCompat;
import android.util.Log;
import android.view.KeyEvent;

import java.util.List;

/**
 * Controls the active music/media player via MediaSessionManager when Notification Access is
 * available, and falls back to AudioManager.dispatchMediaKeyEvent so basic controls work
 * even before Notification Access is granted or when a player uses legacy MEDIA_BUTTON receivers.
 */
public class PulsixMediaController {

    private static final String TAG = "PulsixMedia";
    private static final long SEEK_STEP_MS = 10_000L;

    private final Context context;
    private final AudioManager audioManager;

    public PulsixMediaController(Context context) {
        this.context = context.getApplicationContext();
        this.audioManager = (AudioManager) this.context.getSystemService(Context.AUDIO_SERVICE);
    }

    private MediaController getActiveController() {
        try {
            MediaSessionManager manager = (MediaSessionManager)
                    context.getSystemService(Context.MEDIA_SESSION_SERVICE);
            if (manager == null) {
                return null;
            }

            ComponentName listener = new ComponentName(
                    context,
                    PulsixNotificationListener.class
            );

            List<MediaController> sessions = manager.getActiveSessions(listener);
            if (sessions.isEmpty()) {
                return null;
            }

            MediaController pausedFallback = null;
            MediaController anyFallback = null;

            for (MediaController controller : sessions) {
                if (context.getPackageName().equals(controller.getPackageName())) {
                    continue;
                }
                if (anyFallback == null) {
                    anyFallback = controller;
                }
                PlaybackState state = controller.getPlaybackState();
                if (state == null) {
                    continue;
                }
                int s = state.getState();
                if (s == PlaybackState.STATE_PLAYING
                        || s == PlaybackState.STATE_BUFFERING
                        || s == PlaybackState.STATE_FAST_FORWARDING
                        || s == PlaybackState.STATE_REWINDING) {
                    return controller;
                }
                if (pausedFallback == null
                        && s != PlaybackState.STATE_NONE
                        && s != PlaybackState.STATE_STOPPED) {
                    pausedFallback = controller;
                }
            }

            return pausedFallback != null ? pausedFallback : anyFallback;
        } catch (SecurityException e) {
            return null;
        }
    }

    public boolean playPause() {
        MediaController controller = getActiveController();
        if (controller != null) {
            PlaybackState state = controller.getPlaybackState();
            if (state != null && state.getState() == PlaybackState.STATE_PLAYING) {
                controller.getTransportControls().pause();
            } else {
                controller.getTransportControls().play();
            }
            return true;
        }
        return dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
    }

    public boolean next() {
        MediaController controller = getActiveController();
        if (controller != null) {
            controller.getTransportControls().skipToNext();
            return true;
        }
        return dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT);
    }

    public boolean previous() {
        MediaController controller = getActiveController();
        if (controller != null) {
            controller.getTransportControls().skipToPrevious();
            return true;
        }
        return dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS);
    }

    public boolean stop() {
        MediaController controller = getActiveController();
        if (controller != null) {
            controller.getTransportControls().stop();
            return true;
        }
        return dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_STOP);
    }

    public boolean restartCurrent() {
        MediaController controller = getActiveController();
        if (controller == null) {
            return dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS);
        }

        PlaybackState state = controller.getPlaybackState();
        if (state != null && (state.getActions() & PlaybackState.ACTION_SEEK_TO) != 0) {
            controller.getTransportControls().seekTo(0);
            return true;
        }
        controller.getTransportControls().skipToPrevious();
        return true;
    }

    public boolean fastForward() {
        MediaController controller = getActiveController();
        if (controller != null) {
            PlaybackState state = controller.getPlaybackState();
            if (state != null && (state.getActions() & PlaybackState.ACTION_SEEK_TO) != 0) {
                long newPos = Math.max(0L, state.getPosition() + SEEK_STEP_MS);
                MediaMetadata metadata = controller.getMetadata();
                if (metadata != null && metadata.containsKey(MediaMetadata.METADATA_KEY_DURATION)) {
                    long duration = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION);
                    if (duration > 0) {
                        newPos = Math.min(newPos, duration);
                    }
                }
                controller.getTransportControls().seekTo(newPos);
                return true;
            }
            controller.getTransportControls().fastForward();
            return true;
        }
        return dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD);
    }

    public boolean rewind() {
        MediaController controller = getActiveController();
        if (controller != null) {
            PlaybackState state = controller.getPlaybackState();
            if (state != null && (state.getActions() & PlaybackState.ACTION_SEEK_TO) != 0) {
                long newPos = Math.max(0L, state.getPosition() - SEEK_STEP_MS);
                controller.getTransportControls().seekTo(newPos);
                return true;
            }
            controller.getTransportControls().rewind();
            return true;
        }
        return dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_REWIND);
    }

    public boolean toggleRepeat() {
        MediaController controller = getActiveController();
        if (controller == null) {
            return false;
        }

        try {
            MediaSessionCompat.Token token =
                    MediaSessionCompat.Token.fromToken(controller.getSessionToken());
            MediaControllerCompat compatController =
                    new MediaControllerCompat(context, token);

            PlaybackStateCompat compatState = compatController.getPlaybackState();
            if (compatState != null
                    && compatState.getActions() != 0
                    && (compatState.getActions() & PlaybackStateCompat.ACTION_SET_REPEAT_MODE) == 0) {
                Log.d(TAG, "Player does not advertise ACTION_SET_REPEAT_MODE; attempting anyway");
            }

            int currentMode = compatController.getRepeatMode();
            int newMode = (currentMode == PlaybackStateCompat.REPEAT_MODE_ONE)
                    ? PlaybackStateCompat.REPEAT_MODE_NONE
                    : PlaybackStateCompat.REPEAT_MODE_ONE;

            compatController.getTransportControls().setRepeatMode(newMode);
            return true;
        } catch (Exception e) {
            Log.w(TAG, "Failed to toggle repeat mode", e);
            return false;
        }
    }

    public boolean toggleShuffle() {
        MediaController controller = getActiveController();
        if (controller == null) {
            return false;
        }

        try {
            MediaSessionCompat.Token token =
                    MediaSessionCompat.Token.fromToken(controller.getSessionToken());
            MediaControllerCompat compatController =
                    new MediaControllerCompat(context, token);

            int currentShuffle = compatController.getShuffleMode();
            int newShuffle = (currentShuffle == PlaybackStateCompat.SHUFFLE_MODE_ALL)
                    ? PlaybackStateCompat.SHUFFLE_MODE_NONE
                    : PlaybackStateCompat.SHUFFLE_MODE_ALL;

            compatController.getTransportControls().setShuffleMode(newShuffle);
            return true;
        } catch (Exception e) {
            Log.w(TAG, "Failed to toggle shuffle mode", e);
            return false;
        }
    }

    public String getRepeatSupportInfo() {
        if (!PulsixNotificationListener.isEnabled(context)) {
            return "Notification Access is not enabled.\n\n"
                    + "Play/Pause, Next, and Previous work via fallback media keys, "
                    + "but Repeat Toggle, Shuffle Toggle, and Song Restart work best with "
                    + "Notification Access enabled.";
        }

        MediaController controller = getActiveController();
        if (controller == null) {
            return "No active music session found.\nStart playing a song in Spotify, "
                    + "YouTube Music, or your music player, then check again.";
        }

        StringBuilder info = new StringBuilder();
        info.append("Player: ").append(controller.getPackageName());

        MediaMetadata meta = controller.getMetadata();
        if (meta != null) {
            String title = meta.getString(MediaMetadata.METADATA_KEY_TITLE);
            if (title != null && !title.isEmpty()) {
                info.append("\nTrack: ").append(title);
            }
        }

        PlaybackState state = controller.getPlaybackState();
        if (state != null) {
            info.append("\nPlayback state: ").append(state.getState());
            info.append("\nSeek supported: ")
                    .append((state.getActions() & PlaybackState.ACTION_SEEK_TO) != 0);
        }

        try {
            MediaSessionCompat.Token token =
                    MediaSessionCompat.Token.fromToken(controller.getSessionToken());
            MediaControllerCompat compat = new MediaControllerCompat(context, token);
            PlaybackStateCompat compatState = compat.getPlaybackState();
            boolean repeatBit = compatState != null
                    && (compatState.getActions() & PlaybackStateCompat.ACTION_SET_REPEAT_MODE) != 0;
            info.append("\nRepeat mode: ").append(compat.getRepeatMode())
                    .append(" (advertised: ").append(repeatBit).append(")");
            info.append("\nShuffle mode: ").append(compat.getShuffleMode());
        } catch (Exception ignored) {
        }

        return info.toString();
    }

    private boolean dispatchMediaKey(int keyCode) {
        if (audioManager == null) {
            return false;
        }
        long now = SystemClock.uptimeMillis();
        audioManager.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0));
        audioManager.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0));
        return true;
    }
}
