package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.SetDraft;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import java.util.List;

/** The rows of an exercise that wait for their tick: how many there are and which numbers stand in them. */
public final class OpenSets {
    /** A drop set takes about a fifth off the bar. */
    private static final double DROP_SHARE = 0.8;

    private OpenSets() {
    }

    /**
     * Makes the list fit the plan. Sets the user added, warm-ups and drop sets always stay.
     *
     * @param open      changed in place
     * @param remaining how many sets of the plan are not done yet
     */
    public static void fit(List<SetDraft> open, int remaining) {
        int planned = 0;
        int end = 0;
        for (int i = 0; i < open.size(); i++) {
            if (ofPlan(open.get(i))) {
                planned++;
                end = i + 1;
            }
        }
        for (; planned < remaining; planned++) {
            open.add(end++, new SetDraft());
        }
        // The newest rows go first, and one the user has changed only when no other is left.
        while (planned > remaining) {
            int last = -1;
            for (int i = 0; i < open.size(); i++) {
                boolean better = last < 0 || open.get(i).isUntouched() || !open.get(last).isUntouched();
                if (ofPlan(open.get(i)) && better) {
                    last = i;
                }
            }
            open.remove(last);
            planned--;
        }
    }

    /** Takes a logged row out. When it was an added one, a row of the plan stays open in its place. */
    public static void done(List<SetDraft> open, SetDraft logged) {
        open.remove(logged);
        if (logged.isAdded() && logged.fillsPlan()) {
            for (int i = open.size() - 1; i >= 0; i--) {
                if (ofPlan(open.get(i))) {
                    open.get(i).setAdded(true);
                    return;
                }
            }
        }
    }

    private static boolean ofPlan(SetDraft draft) {
        return draft.fillsPlan() && !draft.isAdded();
    }

    /** Kilograms: what the user typed, or the suggestion for this kind of set. 0 when nothing is known. */
    public static double weight(SetDraft draft, Workout workout, Exercise exercise, Prescription target, Gym gym) {
        if (draft.getWeight() != null) {
            return draft.getWeight();
        }
        double usual = workingWeight(workout, exercise, target);
        if (SetEntry.TYPE_WARMUP.equals(draft.getType())) {
            WarmUpLadder.Step step = nextWarmUp(workout, exercise, target, gym);
            return step == null ? usual : step.weight;
        }
        // An unknown weight stays unknown: rounding 0 would give the empty bar.
        boolean lighter = SetEntry.TYPE_DROP.equals(draft.getType()) && exercise.isWeighted() && usual > 0;
        return lighter ? exercise.roundDown(usual * DROP_SHARE, gym) : usual;
    }

    public static int reps(SetDraft draft, Workout workout, Exercise exercise, Prescription target, Gym gym) {
        if (draft.getReps() != null) {
            return draft.getReps();
        }
        if (SetEntry.TYPE_WARMUP.equals(draft.getType())) {
            WarmUpLadder.Step step = nextWarmUp(workout, exercise, target, gym);
            if (step != null) {
                return step.reps;
            }
        }
        SetEntry last = last(workout, exercise);
        return last == null ? target.getReps() : last.getReps();
    }

    /** The weight of the last planned set of today, else of the target. */
    public static double workingWeight(Workout workout, Exercise exercise, Prescription target) {
        SetEntry last = last(workout, exercise);
        return last == null ? target.getWeight() : last.getWeight();
    }

    private static SetEntry last(Workout workout, Exercise exercise) {
        List<SetEntry> done = workout.progressSets(exercise.getId());
        return done.isEmpty() ? null : done.get(done.size() - 1);
    }

    private static WarmUpLadder.Step nextWarmUp(Workout workout, Exercise exercise, Prescription target, Gym gym) {
        List<WarmUpLadder.Step> steps = warmUps(workout, exercise, target, gym);
        return steps.isEmpty() ? null : steps.get(Math.min(WarmUpLadder.done(workout, exercise), steps.size() - 1));
    }

    /** The way up to the working weight of now. */
    public static List<WarmUpLadder.Step> warmUps(Workout workout, Exercise exercise, Prescription target, Gym gym) {
        SetEntry last = last(workout, exercise);
        return WarmUpLadder.steps(exercise, workingWeight(workout, exercise, target),
                last == null ? target.getReps() : last.getReps(), gym, WarmUpLadder.alreadyWarm(workout, exercise));
    }
}
