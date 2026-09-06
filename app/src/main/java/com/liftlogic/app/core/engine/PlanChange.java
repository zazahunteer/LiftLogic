package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.UserProfile;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A suggested change of the plan as "before and after". Making one changes nothing: the plan becomes
 * the new one only when the user accepts it. It does not matter who suggests it, the AI coach or the
 * review of the app: the limits are the same, and they are checked here and not by the one who suggests.
 */
public final class PlanChange {

    /** Why there is nothing to accept. */
    public enum Refusal { NONE, LOCKED, NO_EXERCISE }

    /** One line of the plan that gets another number of sets. */
    public static final class Line {
        /** The place of the day in the plan, from 0. */
        public final int day;
        public final String exerciseId;
        public final int setsBefore;
        public final int setsAfter;

        private Line(int day, String exerciseId, int setsBefore, int setsAfter) {
            this.day = day;
            this.exerciseId = exerciseId;
            this.setsBefore = setsBefore;
            this.setsAfter = setsAfter;
        }
    }

    public final MuscleGroup muscle;
    /** What was really possible. It can be less than what was asked. */
    public final int change;
    public final Refusal refusal;
    private final int asked;
    public final List<Line> lines;
    /** Sets of the muscle in one week of the plan, with the half sets of other exercises. */
    public final double weekBefore;
    public final double weekAfter;
    public final VolumeCalculator.Target target;
    private final List<DayPlan> before;
    private final List<DayPlan> after;

    /**
     * @param before a copy of the plan of the profile
     * @param after  another copy. It is changed here.
     */
    public PlanChange(UserProfile profile, List<DayPlan> before, List<DayPlan> after, MuscleGroup muscle, int asked) {
        this.muscle = muscle;
        this.asked = asked;
        this.before = before;
        this.after = after;
        change = profile.planLocked() ? 0 : PlanAdjuster.changeSets(after, muscle, asked);
        refusal = profile.planLocked() ? Refusal.LOCKED : change == 0 ? Refusal.NO_EXERCISE : Refusal.NONE;
        lines = Collections.unmodifiableList(compare(before, after));
        int days = profile.getTrainingDays().size();
        weekBefore = PlanAdjuster.weeklySets(before, days).get(muscle);
        weekAfter = PlanAdjuster.weeklySets(after, days).get(muscle);
        target = VolumeCalculator.targetFor(muscle, profile);
    }

    private static List<Line> compare(List<DayPlan> before, List<DayPlan> after) {
        List<Line> changed = new ArrayList<>();
        for (int day = 0; day < before.size(); day++) {
            List<PlannedExercise> old = before.get(day).getExercises();
            for (int i = 0; i < old.size(); i++) {
                int sets = after.get(day).getExercises().get(i).getSets();
                if (sets != old.get(i).getSets()) {
                    changed.add(new Line(day, old.get(i).getExerciseId(), old.get(i).getSets(), sets));
                }
            }
        }
        return changed;
    }

    public boolean asksForMore() {
        return asked > 0;
    }

    /** True when the change leaves the goal of the muscle on the side it moves to. The user may still want it. */
    public boolean leavesGoal() {
        VolumeCalculator.Status status = VolumeCalculator.status(weekAfter, target);
        return change > 0 && status == VolumeCalculator.Status.ABOVE
                || change < 0 && status == VolumeCalculator.Status.BELOW;
    }

    /** The changed days that become longer than the time the user has for a workout, by their place in the plan. */
    public List<Integer> tooLongDays(UserProfile profile, int defaultRest) {
        List<Integer> days = new ArrayList<>();
        for (Line line : lines) {
            boolean longer = line.setsAfter > line.setsBefore;
            if (longer && !days.contains(line.day)
                    && SessionTime.minutes(after.get(line.day), profile, defaultRest) > profile.getSessionMinutes()) {
                days.add(line.day);
            }
        }
        return days;
    }

    public List<DayPlan> before() {
        return before;
    }

    public List<DayPlan> after() {
        return after;
    }
}
