package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.Workout;

import java.util.List;

/**
 * The one state change "the workout is finished". It happens once per session id:
 * a second tap, a retry after an error, a recreated screen or a replayed sync never
 * finishes the same workout again, so nothing is counted twice and the time of
 * completion stays the first one.
 */
public final class WorkoutCompletion {

    /** After this long without a set the user has most likely left without Finish. A product setting. */
    public static final long FORGOTTEN_MILLIS = 3 * 3600_000L;
    /** No workout lasts this long. Used only for old records that have no moments of sets. */
    private static final int LONGEST_SECONDS = 6 * 3600;

    private WorkoutCompletion() {
    }

    /** The last sign of life of the workout: a set, the return after a pause, or the start. */
    public static long lastMoment(Workout workout) {
        long last = workout.getDateMillis();
        for (long time : moments(workout)) {
            last = Math.max(last, time);
        }
        return last;
    }

    /** True when an open workout stands still for so long that the user has to say what to do with it. */
    public static boolean forgotten(Workout workout, long nowMillis) {
        return !workout.isFinished() && nowMillis - lastMoment(workout) > FORGOTTEN_MILLIS;
    }

    /** The training time so far, without long pauses. The clock on the screen shows this. */
    public static long activeMillis(Workout workout, long nowMillis) {
        return SessionClock.activeMillis(workout.getDateMillis(), moments(workout), nowMillis);
    }

    private static List<Long> moments(Workout workout) {
        List<Long> moments = workout.setTimes();
        moments.add(workout.getResumedAtMillis());
        return moments;
    }

    /**
     * The length to show for a finished workout. Older versions counted the hours after a
     * forgotten Finish too. Such a record is shown with the time of its sets and is not rewritten.
     *
     * @return seconds, or 0 when the real length can not be known
     */
    public static int shownSeconds(Workout workout) {
        int saved = workout.getDurationSeconds();
        long last = lastMoment(workout);
        if (last <= workout.getDateMillis()) {
            return saved > LONGEST_SECONDS ? 0 : saved;
        }
        long end = workout.getDateMillis() + saved * 1000L;
        boolean forgotten = end - last > FORGOTTEN_MILLIS;
        int active = (int) (activeMillis(workout, forgotten ? last : Math.max(end, last)) / 1000);
        return forgotten || saved > LONGEST_SECONDS ? active : saved;
    }

    /** True when {@link #shownSeconds} is not the saved number. */
    public static boolean durationCorrected(Workout workout) {
        return shownSeconds(workout) != workout.getDurationSeconds();
    }

    /** True when the session may be finished: it is still open and has at least one logged set. */
    public static boolean canFinish(Workout workout) {
        return workout != null && !workout.isFinished() && !workout.getSets().isEmpty();
    }

    /**
     * Marks the workout finished. It ends now, or at its last set when it was forgotten.
     * The duration is the training time: long pauses do not count.
     *
     * @return false when it was already finished; then nothing was changed
     */
    public static boolean complete(Workout workout, long nowMillis) {
        if (workout.isFinished()) {
            return false;
        }
        long end = forgotten(workout, nowMillis) ? lastMoment(workout) : nowMillis;
        workout.setDurationSeconds((int) (activeMillis(workout, end) / 1000));
        workout.setFinished(true);
        if (workout.getFinishedAtMillis() <= 0) {
            workout.setFinishedAtMillis(end);
        }
        return true;
    }

    /** Undoes {@link #complete} when the local save failed, so the session stays open and editable. */
    public static void revert(Workout workout, int previousDurationSeconds) {
        workout.setFinished(false);
        workout.setFinishedAtMillis(0);
        workout.setDurationSeconds(previousDurationSeconds);
    }
}
