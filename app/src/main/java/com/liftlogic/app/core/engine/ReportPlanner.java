package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Decides whether the background check has something worth a notification.
 * At most one in seven days, never at night, and silence when there is nothing to say.
 */
public final class ReportPlanner {

    public static final int DAYS_BETWEEN_REPORTS = 7;
    /** Notifications are allowed from this hour ... */
    static final int FIRST_HOUR = 9;
    /** ... and before this one. */
    static final int LAST_HOUR = 21;
    static final int NEGLECTED_AFTER_DAYS = 8;
    /** After a longer break there is nobody to report to. Coming back is not a debt. */
    static final int ACTIVE_WITHIN_DAYS = 14;

    public enum Kind { WEEK, NEGLECTED_MUSCLE }

    public static final class Report {
        public final Kind kind;
        /** Only for {@link Kind#WEEK}. */
        public final WeeklyStats week;
        /** Only for {@link Kind#NEGLECTED_MUSCLE}. */
        public final MuscleGroup muscle;
        public final int days;

        private Report(Kind kind, WeeklyStats week, MuscleGroup muscle, int days) {
            this.kind = kind;
            this.week = week;
            this.muscle = muscle;
            this.days = days;
        }
    }

    private ReportPlanner() {
    }

    /** The cheap part, checked before anything is read from the cloud. */
    public static boolean mayReport(LocalDateTime now, long lastReportDay) {
        long since = now.toLocalDate().toEpochDay() - lastReportDay;
        // A date in the future means the clock of the phone was changed: it must not block forever.
        return now.getHour() >= FIRST_HOUR && now.getHour() < LAST_HOUR
                && (since < 0 || since >= DAYS_BETWEEN_REPORTS);
    }

    /** @return the report for now, or null when there is nothing useful to say */
    public static Report plan(List<Workout> workouts, UserProfile profile, LocalDateTime now, long lastReportDay) {
        LocalDate date = now.toLocalDate();
        long today = date.toEpochDay();
        List<Workout> finished = new ArrayList<>();
        long lastWorkout = -1;
        for (Workout workout : workouts) {
            if (workout.isFinished() && !workout.workSets().isEmpty()) {
                finished.add(workout);
                lastWorkout = Math.max(lastWorkout, workout.getEpochDay());
            }
        }
        PauseCalendar pauses = PauseCalendar.of(profile.getPauses());
        if (!mayReport(now, lastReportDay) || lastWorkout < 0 || today - lastWorkout > ACTIVE_WITHIN_DAYS
                || pauses.isPaused(today)) {
            return null;
        }
        if (date.getDayOfWeek() == DayOfWeek.SUNDAY) {
            if (pauses.isPausedWeek(today - DAYS_BETWEEN_REPORTS + 1)) {
                return null;
            }
            WeeklyStats week = WeeklyStats.build(finished, profile, today);
            return week.getWorkouts() == 0 ? null : new Report(Kind.WEEK, week, null, 0);
        }
        for (MuscleGroup muscle : MuscleGroup.values()) {
            int days = WeeklyStats.daysSinceTrained(muscle, finished, today);
            boolean isLong = days - pauses.pausedDays(today - days, today) >= NEGLECTED_AFTER_DAYS;
            if (profile.isPriority(muscle) && isLong) {
                return new Report(Kind.NEGLECTED_MUSCLE, null, muscle, days);
            }
        }
        return null;
    }
}
