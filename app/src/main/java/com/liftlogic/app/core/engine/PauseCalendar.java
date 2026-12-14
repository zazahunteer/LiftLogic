package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.TrainingPause;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/**
 * The days on which nobody expects a workout. Every place that counts training days asks here, so a pause can
 * not be forgotten in one of them. A pause changes what is expected and never what was done.
 */
public final class PauseCalendar {
    public static final int LONGEST_DAYS = 180;
    private static final int WEEK = 7;
    /** A week with this many paused days is a paused week of a block. */
    private static final int MOST_OF_A_WEEK = 4;

    private final List<TrainingPause> pauses;

    private PauseCalendar(List<TrainingPause> pauses) {
        this.pauses = pauses;
    }

    /** @param saved the pauses of the profile. Null and broken ones are left out: old profiles have none. */
    public static PauseCalendar of(Collection<TrainingPause> saved) {
        List<TrainingPause> clean = new ArrayList<>();
        if (saved != null) {
            for (TrainingPause pause : saved) {
                if (pause != null && pause.getToEpochDay() >= pause.getFromEpochDay() && pause.getFromEpochDay() > 0) {
                    clean.add(pause);
                }
            }
        }
        clean.sort(Comparator.comparingLong(TrainingPause::getFromEpochDay));
        return new PauseCalendar(clean);
    }

    /** The pause of this day, or null. */
    public TrainingPause on(long day) {
        for (TrainingPause pause : pauses) {
            if (day >= pause.getFromEpochDay() && day <= pause.getToEpochDay()) {
                return pause;
            }
        }
        return null;
    }

    /** The pause of this day, else the next one, or null. */
    public TrainingPause nowOrNext(long day) {
        for (TrainingPause pause : pauses) {
            if (pause.getToEpochDay() >= day) {
                return pause;
            }
        }
        return null;
    }

    public boolean isPaused(long day) {
        return on(day) != null;
    }

    /** This day, or the first day after the pause it is in. */
    public long nextFree(long day) {
        long free = day;
        for (TrainingPause pause = on(free); pause != null; pause = on(free)) {
            free = pause.getToEpochDay() + 1;
        }
        return free;
    }

    /** Paused days between two days, both included. */
    public int pausedDays(long from, long to) {
        int count = 0;
        for (long day = from; day <= to; day++) {
            count += isPaused(day) ? 1 : 0;
        }
        return count;
    }

    /** The first training day on or after this day that is not paused, or -1 without training days. */
    public long nextTraining(Collection<Integer> trainingDays, long day) {
        if (trainingDays.isEmpty()) {
            return -1;
        }
        long next = nextFree(day);
        while (!trainingDays.contains(LocalDate.ofEpochDay(next).getDayOfWeek().getValue())) {
            next = nextFree(next + 1);
        }
        return next;
    }

    /** How many training days are expected between two days, both included. */
    public int expected(Collection<Integer> trainingDays, long from, long to) {
        int count = 0;
        for (long day = from; day <= to; day++) {
            boolean trains = trainingDays.contains(LocalDate.ofEpochDay(day).getDayOfWeek().getValue());
            count += trains && !isPaused(day) ? 1 : 0;
        }
        return count;
    }

    /** Most of the seven days from this one are paused. */
    boolean isPausedWeek(long firstDay) {
        return pausedDays(firstDay, firstDay + WEEK - 1) >= MOST_OF_A_WEEK;
    }

    /**
     * The first days of the weeks of the block that this day belongs to. A paused week is no week of the block,
     * so the block waits. In a paused week the block is already at the week that comes next.
     */
    public long[] blockWeeks(long start, int weeks, long day) {
        long week = start;
        while (true) {
            long[] block = new long[weeks];
            for (int i = 0; i < weeks; i++) {
                while (isPausedWeek(week)) {
                    week += WEEK;
                }
                block[i] = week;
                week += WEEK;
            }
            if (day < week) {
                return block;
            }
        }
    }

    /** The first day of a block whose last week begins on this day. Paused weeks before it do not count. */
    long startOfBlockEndingWith(long lastWeek, int weeks) {
        long start = lastWeek;
        for (int left = weeks - 1; left > 0; ) {
            start -= WEEK;
            left -= isPausedWeek(start) ? 0 : 1;
        }
        return start;
    }

    /** The number of the week from 1. In a paused week it is the next one. */
    public static int weekOf(long[] block, long day) {
        for (int i = 0; i < block.length; i++) {
            if (day < block[i] + WEEK) {
                return i + 1;
            }
        }
        return block.length;
    }

    /** A new list with this pause in it. Pauses that touch or overlap become one. */
    public static List<TrainingPause> with(Collection<TrainingPause> saved, long from, long to) {
        long first = from;
        long last = Math.min(to, from + LONGEST_DAYS - 1);
        List<TrainingPause> result = new ArrayList<>();
        for (TrainingPause pause : of(saved).pauses) {
            if (pause.getFromEpochDay() <= last + 1 && pause.getToEpochDay() >= first - 1) {
                first = Math.min(first, pause.getFromEpochDay());
                last = Math.max(last, pause.getToEpochDay());
            } else {
                result.add(new TrainingPause(pause.getFromEpochDay(), pause.getToEpochDay()));
            }
        }
        result.add(new TrainingPause(first, last));
        result.sort(Comparator.comparingLong(TrainingPause::getFromEpochDay));
        return result;
    }

    /** A new list where training goes on from this day. The days before it stay paused. */
    public static List<TrainingPause> endedOn(Collection<TrainingPause> saved, long day) {
        List<TrainingPause> result = new ArrayList<>();
        for (TrainingPause pause : of(saved).pauses) {
            boolean now = day >= pause.getFromEpochDay() && day <= pause.getToEpochDay();
            if (!now) {
                result.add(new TrainingPause(pause.getFromEpochDay(), pause.getToEpochDay()));
            } else if (pause.getFromEpochDay() < day) {
                result.add(new TrainingPause(pause.getFromEpochDay(), day - 1));
            }
        }
        return result;
    }
}
