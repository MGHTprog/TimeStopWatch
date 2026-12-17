package com.mght.timestopwatch;

import org.junit.Test;

import static org.junit.Assert.*;

public class CountdownTimerTest {
    @Test public void waitsForDeadlineAndFinishesExactlyOnce() {
        CountdownTimer timer = new CountdownTimer();
        timer.setDuration(2);
        timer.start(1000);
        assertEquals(2, timer.remainingSeconds(1001));
        assertEquals(1, timer.remainingSeconds(2999));
        assertFalse(timer.finishIfDue(2999));
        assertTrue(timer.finishIfDue(3000));
        assertTrue(timer.isFinished());
        assertFalse(timer.isRunning());
        assertEquals(0, timer.remainingSeconds(3000));
        assertFalse(timer.finishIfDue(12000));

        timer.start(13000);
        assertFalse(timer.isFinished());
        assertEquals(2, timer.remainingSeconds(13000));
        assertTrue(timer.finishIfDue(15000));
    }

    @Test public void pausedTimeDoesNotCountAndResetKeepsDuration() {
        CountdownTimer timer = new CountdownTimer();
        timer.setDuration(3);
        timer.start(1000);
        timer.pause(2500);
        assertTrue(timer.isPaused());
        assertEquals(2, timer.remainingSeconds(80000));
        assertFalse(timer.finishIfDue(80000));
        timer.start(80000);
        assertFalse(timer.finishIfDue(81499));
        assertTrue(timer.finishIfDue(81500));
        timer.reset();
        assertFalse(timer.isFinished());
        assertEquals(3, timer.remainingSeconds(82000));
    }

    @Test public void restoringUsesOriginalDeadlineAndDoesNotReplayCompletedTimer() {
        CountdownTimer timer = new CountdownTimer();
        timer.restore(4, 1000, 10000, true, false);
        assertEquals(1, timer.remainingSeconds(12999));
        assertTrue(timer.finishIfDue(23000));

        CountdownTimer restored = new CountdownTimer();
        restored.restore(timer.durationSeconds(), timer.accumulated(), timer.startedAt(),
                timer.isRunning(), timer.isFinished());
        assertEquals(0, restored.remainingSeconds(23001));
        assertTrue(restored.isFinished());
        assertFalse(restored.finishIfDue(23001));
    }

    @Test(expected = IllegalArgumentException.class)
    public void zeroDurationIsRejected() {
        new CountdownTimer().setDuration(0);
    }
}
