package com.pulsix.app;

import org.junit.Test;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ButtonGestureDetectorTest {

    private static final class FakeScheduler implements ButtonGestureDetector.Scheduler {
        private static final class Pending {
            final Runnable task;
            final long runAtMs;

            Pending(Runnable task, long runAtMs) {
                this.task = task;
                this.runAtMs = runAtMs;
            }
        }

        long nowMs = 0L;
        final List<Pending> queue = new ArrayList<>();

        @Override
        public void postDelayed(Runnable task, long delayMs) {
            removeCallbacks(task);
            queue.add(new Pending(task, nowMs + delayMs));
        }

        @Override
        public void removeCallbacks(Runnable task) {
            for (int i = queue.size() - 1; i >= 0; i--) {
                if (queue.get(i).task == task) {
                    queue.remove(i);
                }
            }
        }

        void advanceBy(long deltaMs) {
            long target = nowMs + deltaMs;
            while (true) {
                Pending next = null;
                for (Pending p : queue) {
                    if (p.runAtMs <= target && (next == null || p.runAtMs < next.runAtMs)) {
                        next = p;
                    }
                }
                if (next == null) {
                    break;
                }
                queue.remove(next);
                nowMs = next.runAtMs;
                next.task.run();
            }
            nowMs = target;
        }
    }

    private static final class FakeConfig implements ButtonGestureDetector.ConfigProvider {
        final Map<LogicalButton, Map<PressGesture, ButtonAction>> map = new EnumMap<>(LogicalButton.class);

        FakeConfig() {
            for (LogicalButton b : LogicalButton.values()) {
                Map<PressGesture, ButtonAction> inner = new EnumMap<>(PressGesture.class);
                for (PressGesture g : PressGesture.values()) {
                    inner.put(g, g == PressGesture.SINGLE ? ButtonAction.SYSTEM_DEFAULT : ButtonAction.NONE);
                }
                map.put(b, inner);
            }
        }

        void set(LogicalButton b, PressGesture g, ButtonAction action) {
            map.get(b).put(g, action);
        }

        @Override
        public ButtonAction getAction(LogicalButton button, PressGesture gesture) {
            return map.get(button).get(gesture);
        }

        @Override
        public long getDoubleTapWindowMs() {
            return 350L;
        }

        @Override
        public long getLongPressTimeMs() {
            return 550L;
        }
    }

    @Test
    public void defaultButtonPassesThroughWithoutIntercepting() {
        FakeScheduler scheduler = new FakeScheduler();
        FakeConfig config = new FakeConfig();
        List<String> events = new ArrayList<>();

        ButtonGestureDetector detector = new ButtonGestureDetector(
                scheduler,
                config,
                (b, g, a) -> events.add(b + ":" + g + ":" + a)
        );

        assertFalse(detector.shouldIntercept(LogicalButton.VOLUME_UP));
        assertFalse(detector.onKeyDown(LogicalButton.VOLUME_UP, false, false));
        assertFalse(detector.onKeyUp(LogicalButton.VOLUME_UP, false));
        assertTrue(events.isEmpty());
    }

    @Test
    public void singlePressExecutesImmediatelyWhenNoDoubleOrTripleAssigned() {
        FakeScheduler scheduler = new FakeScheduler();
        FakeConfig config = new FakeConfig();
        config.set(LogicalButton.VOLUME_UP, PressGesture.SINGLE, ButtonAction.NEXT_TRACK);
        config.set(LogicalButton.VOLUME_UP, PressGesture.LONG, ButtonAction.VOLUME_UP);

        List<String> events = new ArrayList<>();
        ButtonGestureDetector detector = new ButtonGestureDetector(
                scheduler,
                config,
                (b, g, a) -> events.add(b + ":" + g + ":" + a)
        );

        assertTrue(detector.onKeyDown(LogicalButton.VOLUME_UP, false, false));
        scheduler.advanceBy(80L);
        assertTrue(detector.onKeyUp(LogicalButton.VOLUME_UP, false));

        // Zero delay — fires immediately on release!
        assertEquals(1, events.size());
        assertEquals("VOLUME_UP:SINGLE:NEXT_TRACK", events.get(0));
    }

    @Test
    public void doubleAndTripleTapAndSingleFallbackWorkAccurately() {
        FakeScheduler scheduler = new FakeScheduler();
        FakeConfig config = new FakeConfig();
        config.set(LogicalButton.PLAY_PAUSE, PressGesture.SINGLE, ButtonAction.PLAY_PAUSE);
        config.set(LogicalButton.PLAY_PAUSE, PressGesture.DOUBLE, ButtonAction.NEXT_TRACK);
        config.set(LogicalButton.PLAY_PAUSE, PressGesture.TRIPLE, ButtonAction.RESTART_TRACK);

        List<String> events = new ArrayList<>();
        ButtonGestureDetector detector = new ButtonGestureDetector(
                scheduler,
                config,
                (b, g, a) -> events.add(b + ":" + g + ":" + a)
        );

        // Single tap waits for window
        detector.onKeyDown(LogicalButton.PLAY_PAUSE, false, false);
        scheduler.advanceBy(60L);
        detector.onKeyUp(LogicalButton.PLAY_PAUSE, false);
        assertTrue(events.isEmpty());
        scheduler.advanceBy(350L);
        assertEquals(1, events.size());
        assertEquals("PLAY_PAUSE:SINGLE:PLAY_PAUSE", events.get(0));

        // Double tap waits for possible 3rd tap, then emits DOUBLE
        detector.onKeyDown(LogicalButton.PLAY_PAUSE, false, false);
        scheduler.advanceBy(50L);
        detector.onKeyUp(LogicalButton.PLAY_PAUSE, false);
        scheduler.advanceBy(100L);
        detector.onKeyDown(LogicalButton.PLAY_PAUSE, false, false);
        scheduler.advanceBy(50L);
        detector.onKeyUp(LogicalButton.PLAY_PAUSE, false);
        scheduler.advanceBy(350L);
        assertEquals(2, events.size());
        assertEquals("PLAY_PAUSE:DOUBLE:NEXT_TRACK", events.get(1));

        // Triple tap triggers immediately on 3rd release
        for (int i = 0; i < 3; i++) {
            detector.onKeyDown(LogicalButton.PLAY_PAUSE, false, false);
            scheduler.advanceBy(40L);
            detector.onKeyUp(LogicalButton.PLAY_PAUSE, false);
            if (i < 2) {
                scheduler.advanceBy(80L);
            }
        }
        assertEquals(3, events.size());
        assertEquals("PLAY_PAUSE:TRIPLE:RESTART_TRACK", events.get(2));
    }

    @Test
    public void longPressFiresWhileHeldAndRepeatsOnlyForVolume() {
        FakeScheduler scheduler = new FakeScheduler();
        FakeConfig config = new FakeConfig();
        config.set(LogicalButton.VOLUME_UP, PressGesture.SINGLE, ButtonAction.NEXT_TRACK);
        config.set(LogicalButton.VOLUME_UP, PressGesture.LONG, ButtonAction.VOLUME_UP);

        List<String> events = new ArrayList<>();
        ButtonGestureDetector detector = new ButtonGestureDetector(
                scheduler,
                config,
                (b, g, a) -> events.add(b + ":" + g + ":" + a)
        );

        detector.onKeyDown(LogicalButton.VOLUME_UP, false, false);
        scheduler.advanceBy(550L);
        assertEquals(1, events.size());
        assertEquals("VOLUME_UP:LONG:VOLUME_UP", events.get(0));

        // Hold another 360ms -> two volume repeat steps
        scheduler.advanceBy(360L);
        assertEquals(3, events.size());

        // Release -> no extra single tap!
        detector.onKeyUp(LogicalButton.VOLUME_UP, false);
        scheduler.advanceBy(500L);
        assertEquals(3, events.size());
    }

    @Test
    public void switchingButtonsFlushesPendingTap() {
        FakeScheduler scheduler = new FakeScheduler();
        FakeConfig config = new FakeConfig();
        config.set(LogicalButton.PLAY_PAUSE, PressGesture.SINGLE, ButtonAction.PLAY_PAUSE);
        config.set(LogicalButton.PLAY_PAUSE, PressGesture.DOUBLE, ButtonAction.NEXT_TRACK);
        config.set(LogicalButton.VOLUME_DOWN, PressGesture.SINGLE, ButtonAction.PREVIOUS_TRACK);

        List<String> events = new ArrayList<>();
        ButtonGestureDetector detector = new ButtonGestureDetector(
                scheduler,
                config,
                (b, g, a) -> events.add(b + ":" + g + ":" + a)
        );

        detector.onKeyDown(LogicalButton.PLAY_PAUSE, false, false);
        scheduler.advanceBy(50L);
        detector.onKeyUp(LogicalButton.PLAY_PAUSE, false);
        scheduler.advanceBy(100L);

        // Press Volume Down before 350ms elapsed -> flushes PLAY_PAUSE single immediately
        detector.onKeyDown(LogicalButton.VOLUME_DOWN, false, false);
        assertEquals(1, events.size());
        assertEquals("PLAY_PAUSE:SINGLE:PLAY_PAUSE", events.get(0));

        scheduler.advanceBy(50L);
        detector.onKeyUp(LogicalButton.VOLUME_DOWN, false);
        assertEquals(2, events.size());
        assertEquals("VOLUME_DOWN:SINGLE:PREVIOUS_TRACK", events.get(1));
    }
}

