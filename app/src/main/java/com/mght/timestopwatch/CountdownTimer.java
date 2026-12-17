package com.mght.timestopwatch;

/** A countdown with a single completion transition. The caller supplies monotonic time. */
final class CountdownTimer {
    static final int DEFAULT_SECONDS = 5 * 60;
    static final int MAX_SECONDS = 100 * 60 * 60 - 1;

    private final TimerSession timer = new TimerSession();
    private int durationSeconds = DEFAULT_SECONDS;
    private boolean finished;

    int durationSeconds() { return durationSeconds; }
    boolean isRunning() { return timer.isRunning(); }
    boolean isFinished() { return finished; }
    boolean isPaused() { return !finished && !isRunning() && timer.getAccumulated() > 0; }
    long accumulated() { return timer.getAccumulated(); }
    long startedAt() { return timer.getStartedAt(); }

    void setDuration(int seconds) {
        if (seconds < 1 || seconds > MAX_SECONDS) throw new IllegalArgumentException("Invalid duration");
        durationSeconds = seconds;
        reset();
    }

    void start(long now) {
        if (finished) reset();
        timer.start(now);
    }

    void pause(long now) { timer.pause(now); }

    void reset() {
        timer.reset();
        finished = false;
    }

    long remainingSeconds(long now) {
        long remaining = Math.max(0, durationSeconds * 1000L - timer.elapsed(now));
        // Don't show zero until the full duration has elapsed.
        return (remaining + 999) / 1000;
    }

    boolean finishIfDue(long now) {
        if (!timer.isRunning() || remainingSeconds(now) > 0) return false;
        timer.restore(durationSeconds * 1000L, 0, false);
        finished = true;
        return true;
    }

    void restore(int seconds, long accumulated, long startedAt, boolean running, boolean finished) {
        setDuration(seconds);
        this.finished = finished;
        timer.restore(accumulated, startedAt, running);
    }
}
