package com.liftlogic.app.core.engine;

/** Deterministic rest arithmetic. All durations are milliseconds. Wall time is only for reboot recovery. */
public final class RestClock {
    public String sessionId, setId, exerciseId;
    public long remaining, total, anchorElapsed, anchorWall;
    public long elapsedBeforeAnchor;
    public int boot;
    public boolean paused;
    /** What comes after this rest, kept so a restarted timer can still say it. Null in older clocks. */
    public String nextText, nextSpeech;

    /** Milliseconds until the shown number of seconds changes, so the last tick is at zero and not after it. */
    public static long untilNextSecond(long left) {
        return left <= 0 ? 0 : (left - 1) % 1000 + 1;
    }

    /** How long ago the rest ended. */
    public long lateBy(long elapsed, int currentBoot) {
        return currentBoot != boot || paused ? 0 : Math.max(0, elapsed - anchorElapsed - remaining);
    }

    public long left(long elapsed, long wall, int currentBoot) {
        if (paused) {
            return Math.max(0, remaining);
        }
        if (currentBoot != boot && wall < anchorWall) {
            return 0;
        }
        long passed = currentBoot == boot && elapsed >= anchorElapsed ? elapsed - anchorElapsed : wall - anchorWall;
        return Math.max(0, remaining - Math.max(0, passed));
    }

    public void start(String session, String set, String exercise, long duration, long elapsed, long wall, int bootId) {
        sessionId = session;
        setId = set;
        exerciseId = exercise;
        total = Math.max(0, duration);
        remaining = total;
        anchorElapsed = elapsed;
        anchorWall = wall;
        boot = bootId;
        paused = false;
        elapsedBeforeAnchor = 0;
        nextText = null;
        nextSpeech = null;
    }

    private long spent(long elapsed, long wall, int bootId) {
        long passed = paused ? 0
                : bootId == boot && elapsed >= anchorElapsed ? elapsed - anchorElapsed : Math.max(0, wall - anchorWall);
        return Math.max(elapsedBeforeAnchor, Math.max(0, total - remaining)) + passed;
    }

    public void adjust(long delta, long elapsed, long wall, int bootId) {
        long actualSpent = spent(elapsed, wall, bootId);
        remaining = Math.max(0, left(elapsed, wall, bootId) + delta);
        total = Math.max(0, total + delta);
        elapsedBeforeAnchor = actualSpent;
        anchorElapsed = elapsed;
        anchorWall = wall;
        boot = bootId;
    }

    public void duration(long duration, long elapsed, long wall, int bootId) {
        long spent = spent(elapsed, wall, bootId);
        elapsedBeforeAnchor = spent;
        remaining = Math.max(0, duration - spent);
        total = Math.max(0, duration);
        anchorElapsed = elapsed;
        anchorWall = wall;
        boot = bootId;
    }

    public void toggle(long elapsed, long wall, int bootId) {
        long actualSpent = spent(elapsed, wall, bootId);
        remaining = left(elapsed, wall, bootId);
        elapsedBeforeAnchor = actualSpent;
        anchorElapsed = elapsed;
        anchorWall = wall;
        boot = bootId;
        paused = !paused;
    }
}
