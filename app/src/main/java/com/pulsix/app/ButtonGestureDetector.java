package com.pulsix.app;

/**
 * Deterministic multi-tap and long-press gesture detector for wired headphone buttons.
 * Runs with zero lag when double/triple tap are unassigned on a button, triggers long press
 * immediately at threshold while held, and supports smooth volume hold-repeat.
 */
public class ButtonGestureDetector {

    public interface Scheduler {
        void postDelayed(Runnable task, long delayMs);
        void removeCallbacks(Runnable task);
    }

    public interface ConfigProvider {
        ButtonAction getAction(LogicalButton button, PressGesture gesture);
        long getDoubleTapWindowMs();
        long getLongPressTimeMs();
    }

    public interface Listener {
        void onGestureTriggered(LogicalButton button, PressGesture gesture, ButtonAction action);
    }

    private static final long HOLD_REPEAT_INTERVAL_MS = 180L;

    private final Scheduler scheduler;
    private final ConfigProvider config;
    private final Listener listener;

    private LogicalButton pressedButton = null;
    private boolean longPressFired = false;

    private LogicalButton pendingTapButton = null;
    private int pendingTapCount = 0;

    private final Runnable longPressRunnable = new Runnable() {
        @Override
        public void run() {
            if (pressedButton == null) {
                return;
            }
            LogicalButton button = pressedButton;
            ButtonAction longAction = config.getAction(button, PressGesture.LONG);
            if (!longAction.isAssigned()) {
                return;
            }
            longPressFired = true;
            pendingTapCount = 0;
            pendingTapButton = null;
            scheduler.removeCallbacks(tapWindowRunnable);

            listener.onGestureTriggered(button, PressGesture.LONG, longAction);

            if (isHoldRepeatable(longAction)) {
                scheduler.postDelayed(holdRepeatRunnable, HOLD_REPEAT_INTERVAL_MS);
            }
        }
    };

    private final Runnable holdRepeatRunnable = new Runnable() {
        @Override
        public void run() {
            if (pressedButton == null || !longPressFired) {
                return;
            }
            LogicalButton button = pressedButton;
            ButtonAction longAction = config.getAction(button, PressGesture.LONG);
            if (!isHoldRepeatable(longAction)) {
                return;
            }
            listener.onGestureTriggered(button, PressGesture.LONG, longAction);
            scheduler.postDelayed(this, HOLD_REPEAT_INTERVAL_MS);
        }
    };

    private final Runnable tapWindowRunnable = new Runnable() {
        @Override
        public void run() {
            flushPendingTap();
        }
    };

    public ButtonGestureDetector(
            Scheduler scheduler,
            ConfigProvider config,
            Listener listener
    ) {
        this.scheduler = scheduler;
        this.config = config;
        this.listener = listener;
    }

    /**
     * Returns true if this button should be intercepted by Pulsix instead of passing
     * through untouched to Android. If all gestures on the button are default/unassigned,
     * Pulsix lets Android handle the button natively.
     */
    public boolean shouldIntercept(LogicalButton button) {
        if (button == null) {
            return false;
        }
        ButtonAction single = config.getAction(button, PressGesture.SINGLE);
        ButtonAction dbl = config.getAction(button, PressGesture.DOUBLE);
        ButtonAction triple = config.getAction(button, PressGesture.TRIPLE);
        ButtonAction lng = config.getAction(button, PressGesture.LONG);

        return single != ButtonAction.SYSTEM_DEFAULT
                || dbl.isAssigned()
                || triple.isAssigned()
                || lng.isAssigned();
    }

    public boolean onKeyDown(LogicalButton button, boolean isRepeat, boolean isCanceled) {
        if (button == null || !shouldIntercept(button)) {
            return false;
        }
        if (isCanceled) {
            reset();
            return true;
        }
        if (isRepeat) {
            return true;
        }

        // If user switched to a different button while a multi-tap timer was pending, flush first.
        if (pendingTapButton != null && pendingTapButton != button) {
            flushPendingTap();
        }

        pressedButton = button;
        longPressFired = false;

        scheduler.removeCallbacks(longPressRunnable);
        scheduler.removeCallbacks(holdRepeatRunnable);
        scheduler.removeCallbacks(tapWindowRunnable);

        ButtonAction longAction = config.getAction(button, PressGesture.LONG);
        if (longAction.isAssigned()) {
            scheduler.postDelayed(longPressRunnable, config.getLongPressTimeMs());
        }
        return true;
    }

    public boolean onKeyUp(LogicalButton button, boolean isCanceled) {
        if (button == null || !shouldIntercept(button)) {
            return false;
        }

        scheduler.removeCallbacks(longPressRunnable);
        scheduler.removeCallbacks(holdRepeatRunnable);

        if (isCanceled) {
            pressedButton = null;
            longPressFired = false;
            pendingTapButton = null;
            pendingTapCount = 0;
            scheduler.removeCallbacks(tapWindowRunnable);
            return true;
        }

        if (pressedButton != button) {
            return true;
        }

        pressedButton = null;
        if (longPressFired) {
            longPressFired = false;
            return true;
        }

        boolean doubleAssigned = config.getAction(button, PressGesture.DOUBLE).isAssigned();
        boolean tripleAssigned = config.getAction(button, PressGesture.TRIPLE).isAssigned();

        if (!doubleAssigned && !tripleAssigned) {
            // Fast path: execute single press immediately with 0ms delay.
            dispatchTap(button, 1);
            return true;
        }

        pendingTapButton = button;
        pendingTapCount++;

        if (tripleAssigned && pendingTapCount >= 3) {
            scheduler.removeCallbacks(tapWindowRunnable);
            int count = pendingTapCount;
            pendingTapButton = null;
            pendingTapCount = 0;
            dispatchTap(button, count);
        } else if (!tripleAssigned && doubleAssigned && pendingTapCount >= 2) {
            scheduler.removeCallbacks(tapWindowRunnable);
            int count = pendingTapCount;
            pendingTapButton = null;
            pendingTapCount = 0;
            dispatchTap(button, count);
        } else {
            scheduler.removeCallbacks(tapWindowRunnable);
            scheduler.postDelayed(tapWindowRunnable, config.getDoubleTapWindowMs());
        }

        return true;
    }

    public void reset() {
        scheduler.removeCallbacks(longPressRunnable);
        scheduler.removeCallbacks(holdRepeatRunnable);
        scheduler.removeCallbacks(tapWindowRunnable);
        pressedButton = null;
        longPressFired = false;
        pendingTapButton = null;
        pendingTapCount = 0;
    }

    private void flushPendingTap() {
        scheduler.removeCallbacks(tapWindowRunnable);
        if (pendingTapButton != null && pendingTapCount > 0) {
            LogicalButton button = pendingTapButton;
            int count = pendingTapCount;
            pendingTapButton = null;
            pendingTapCount = 0;
            dispatchTap(button, count);
        }
    }

    private void dispatchTap(LogicalButton button, int count) {
        PressGesture gesture;
        if (count >= 3) {
            gesture = PressGesture.TRIPLE;
        } else if (count == 2) {
            gesture = PressGesture.DOUBLE;
        } else {
            gesture = PressGesture.SINGLE;
        }

        ButtonAction action = config.getAction(button, gesture);
        if (!action.isAssigned()) {
            // e.g. Triple tap assigned while Double tap was NONE -> fall back to Single action.
            gesture = PressGesture.SINGLE;
            action = config.getAction(button, PressGesture.SINGLE);
        }

        if (action == ButtonAction.SYSTEM_DEFAULT) {
            action = button.getNaturalSingleAction();
        }

        listener.onGestureTriggered(button, gesture, action);
    }

    private static boolean isHoldRepeatable(ButtonAction action) {
        return action == ButtonAction.VOLUME_UP || action == ButtonAction.VOLUME_DOWN;
    }
}

