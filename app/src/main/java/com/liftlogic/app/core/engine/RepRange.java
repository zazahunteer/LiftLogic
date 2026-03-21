package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.RangedExercise;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The reps an exercise was trained for: 3-5 on a heavy day, 8-10 on a volume day.
 * A weight only says something about the next workout in the same or a close range.
 */
public final class RepRange {

    /** Two ranges are close when their middles differ by this many reps or less (about one or two plates). */
    private static final double CLOSE_REPS = 2;
    /** Going this much above the asked weight means the user chose another kind of session. */
    private static final double OWN_CHOICE = 1.1;

    public final int min;
    public final int max;
    /** True when nobody asked for this range: it is only the number of reps that was done. */
    private final boolean measured;

    public RepRange(int min, int max) {
        this(min, max, false);
    }

    private RepRange(int min, int max, boolean measured) {
        this.min = min;
        this.max = Math.max(min, max);
        this.measured = measured;
    }

    public static RepRange of(Exercise exercise) {
        return new RepRange(exercise.getMinReps(), exercise.getMaxReps());
    }

    /**
     * The range of a past session: what was asked for, or, when nothing was saved,
     * the reps that were really done.
     *
     * @return null when the session has no usable set of this exercise
     */
    public static RepRange ofSession(Workout session, Exercise exercise) {
        double top = session.progressWeight(exercise.getId());
        int done = typicalReps(session.progressSets(exercise.getId()), top);
        if (done <= 0) {
            return null;
        }
        RepRange asked = asked(session.getPrescriptions().get(exercise.getId()), exercise);
        if (asked == null) {
            return new RepRange(done, done, true);
        }
        double askedWeight = session.getPrescriptions().get(exercise.getId()).getWeight();
        boolean ownChoice = askedWeight > 0 && top > askedWeight * OWN_CHOICE && done < asked.min - 1;
        return ownChoice ? new RepRange(done, done, true) : asked;
    }

    private static RepRange asked(PlannedExercise target, Exercise exercise) {
        if (target == null) {
            return null;
        }
        if (target.getRangeMax() > 0) {
            return new RepRange(target.getRangeMin(), target.getRangeMax());
        }
        if (target.getRepsMax() > 0) {
            // Saved by an older version: the lower number is the target of that day, not the range.
            return new RepRange(Math.min(target.getRepsMin(), target.getRepsMax()), target.getRepsMax());
        }
        return RepRange.of(library(exercise));
    }

    private static Exercise library(Exercise exercise) {
        return exercise instanceof RangedExercise
                ? ((RangedExercise) exercise).getBase() : exercise;
    }

    /** The middle one of the reps done with the heaviest weight. */
    private static int typicalReps(List<SetEntry> sets, double top) {
        List<Integer> reps = new ArrayList<>();
        for (SetEntry set : sets) {
            if (!set.isSyncConflict() && set.getWeight() == top) {
                reps.add(set.getReps());
            }
        }
        Collections.sort(reps);
        return reps.isEmpty() ? 0 : reps.get(reps.size() / 2);
    }

    /** True when a weight from one range can be used as it is in the other. */
    public boolean closeTo(RepRange other) {
        return max == other.max || Math.abs(middle() - other.middle()) <= CLOSE_REPS
                || contains(other) || other.contains(this);
    }

    private boolean contains(RepRange done) {
        return done.measured && done.min >= min && done.max <= max;
    }

    private double middle() {
        return (min + max) / 2.0;
    }

    @Override
    public String toString() {
        return min + "-" + max;
    }
}
