package com.liftlogic.app.core.export;

import com.liftlogic.app.core.model.BackupState;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** When a weekly copy is due, when to say that there is none, and which old copies may go. */
public final class BackupPlan {
    static final int KEEP = 4;
    private static final long WEEK = TimeUnit.DAYS.toMillis(7);
    private static final long LONG_OFFLINE = TimeUnit.DAYS.toMillis(14);
    private static final long LONG_WITHOUT = TimeUnit.DAYS.toMillis(21);

    private BackupPlan() {
    }

    /**
     * The work runs every day and asks here, so a phone that was off for a day does not lose a week. A copy of
     * the phone alone is made complete as soon as there is internet, and after a problem the next day tries again.
     */
    public static boolean isDue(BackupState state, long now) {
        return state.checkedOnPhone || state.problem != null
                || isOld(Math.max(state.copiedMillis, state.checkedMillis), WEEK, now);
    }

    /** After so long without internet a copy of what this phone has is better than none. */
    public static boolean mayUsePhoneOnly(BackupState state, long now) {
        return isOld(Math.max(state.turnedOnMillis, Math.max(state.copiedMillis, state.checkedMillis)), LONG_OFFLINE, now);
    }

    /** Once, until there is a copy again. */
    public static boolean mustWarn(BackupState state, long now) {
        long last = Math.max(state.turnedOnMillis, Math.max(state.copiedMillis, state.checkedMillis));
        return state.on && !state.warned && last > 0 && now >= last && isOld(last, LONG_WITHOUT, now);
    }

    /** A time in the future means that the clock was changed. It must not stop the copies for years. */
    private static boolean isOld(long time, long limit, long now) {
        return time <= 0 || time > now || now - time >= limit;
    }

    /**
     * The copies that are too many, oldest first. One with more workouts than the newest stays: if workouts were
     * lost, it may be the only place that still has them.
     */
    static List<BackupState.Pair> tooMany(List<BackupState.Pair> pairs) {
        List<BackupState.Pair> result = new ArrayList<>();
        int newest = pairs.isEmpty() ? 0 : pairs.get(pairs.size() - 1).workouts;
        boolean lost = pairs.size() > 1 && newest < pairs.get(pairs.size() - 2).workouts;
        for (int i = 0; i < pairs.size() - KEEP && !lost; i++) {
            if (pairs.get(i).workouts <= newest) {
                result.add(pairs.get(i));
            }
        }
        return result;
    }
}
