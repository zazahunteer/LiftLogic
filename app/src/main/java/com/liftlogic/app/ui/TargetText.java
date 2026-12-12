package com.liftlogic.app.ui;

import android.content.Context;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.TargetBasis;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.Prescription;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * Writes a target of the progression engine as text for the screen.
 */
public final class TargetText {

    /** Reasons that say what kind of target this is. The last session does not explain them. */
    private static final Set<Prescription.Reason> WITHOUT_BASIS = EnumSet.of(Prescription.Reason.FIRST_TIME,
            Prescription.Reason.ESTIMATED_START, Prescription.Reason.SIMILAR_START, Prescription.Reason.LIGHT_DAY,
            Prescription.Reason.PLANNED_EASY_WEEK, Prescription.Reason.MAXED_OUT);

    private TargetText() {
    }

    /** For example "3 x 8 · 82.5 kg". */
    public static String target(Context context, Exercise exercise, Prescription target) {
        if (!exercise.isWeighted()) {
            return context.getString(R.string.target_reps, sets(context, target), reps(context, target));
        }
        if (target.getWeight() <= 0) {
            return context.getString(R.string.target_pick_weight, sets(context, target), reps(context, target));
        }
        if (target.getReason() == Prescription.Reason.ESTIMATED_START) {
            return context.getString(R.string.target_estimate, target.getSets(), target.getReps(),
                    Formats.weight(WeightUnits.display(target.getWeight())), WeightUnits.unit());
        }
        return context.getString(R.string.ux_target_units, target.getSets(), target.getReps(),
                Formats.weight(WeightUnits.display(target.getWeight())), WeightUnits.unit());
    }

    /**
     * What the plan line adds to the target: the rep range, the effort and the
     * rest. For example "range 3-5 · 2 RIR · rest 3:00". Empty when the plan says nothing.
     */
    public static String details(Context context, Prescription target) {
        StringBuilder text = new StringBuilder();
        if (target.getRepsMax() > 0) {
            int low = target.getRangeMin() > 0 ? target.getRangeMin() : target.getReps();
            text.append(context.getString(R.string.target_range,
                    Math.min(low, target.getRepsMax()), target.getRepsMax()));
        }
        if (target.getRir() >= 0) {
            append(text, repsLeft(context, target.getRir()));
        }
        if (target.getRestSeconds() > 0) {
            append(text, context.getString(R.string.target_rest, Formats.clock(target.getRestSeconds())));
        }
        return text.toString();
    }

    /** The effort of a set as the reps that could still be done: "2 reps left". */
    static String repsLeft(Context context, int count) {
        return context.getResources().getQuantityString(R.plurals.reps_left, count, count);
    }

    private static void append(StringBuilder text, String part) {
        if (text.length() > 0) {
            text.append(" · ");
        }
        text.append(part);
    }

    /**
     * The reason in a few words, with the numbers it came from: "+2.5 kg: last time every set reached 10 reps".
     *
     * @param basis the session the target was made from, or null when there is none
     */
    public static String why(Context context, Exercise exercise, Prescription target, TargetBasis basis) {
        Prescription.Reason reason = target.getReason();
        boolean heavier = basis != null && basis.change > 0;
        boolean lighter = basis != null && basis.change < 0;
        String step = basis == null ? "" : weight(context, Math.abs(basis.change));
        if (reason == Prescription.Reason.INCREASE_WEIGHT && heavier) {
            return context.getString(R.string.why_increase, step, Collections.min(basis.reps));
        }
        if (reason == Prescription.Reason.ADD_REPS && basis != null) {
            return context.getString(R.string.why_add_reps, sets(context, exercise, basis));
        }
        if (reason == Prescription.Reason.TOO_HEAVY && lighter) {
            return context.getString(R.string.why_too_heavy, step, sets(context, exercise, basis));
        }
        if (reason == Prescription.Reason.DELOAD && lighter) {
            return context.getString(R.string.why_deload, step);
        }
        if (reason == Prescription.Reason.AFTER_DELOAD && heavier) {
            return context.getString(R.string.why_after_deload, step);
        }
        if (reason == Prescription.Reason.HOLD && basis != null) {
            return context.getString(basis.reachedTop() ? R.string.why_hold_no_reserve : R.string.why_hold_recovery);
        }
        if (reason == Prescription.Reason.AS_WRITTEN && missesWeight(exercise, target)) {
            return context.getString(R.string.why_no_weight);
        }
        return withoutNumbers(context, reason);
    }

    /**
     * The one small line on the workout screen: the change with the numbers behind it, "+2.5 kg: you did 10, 10, 10".
     * Where nothing changed it is the range and the rest of the plan.
     */
    static String shortWhy(Context context, Exercise exercise, Prescription target, TargetBasis basis) {
        Prescription.Reason reason = target.getReason();
        boolean byResult = reason == Prescription.Reason.INCREASE_WEIGHT || reason == Prescription.Reason.TOO_HEAVY;
        if (byResult && basis != null && basis.change != 0) {
            String change = (basis.change > 0 ? "+" : "\u2212") + weight(context, Math.abs(basis.change));
            return context.getString(R.string.why_short, change, reps(basis, ", "));
        }
        boolean plain = reason == Prescription.Reason.HOLD || reason == Prescription.Reason.AS_WRITTEN
                && !missesWeight(exercise, target) || basis == null && !WITHOUT_BASIS.contains(reason);
        String details = details(context, target);
        return plain && !details.isEmpty() ? details : why(context, exercise, target, basis);
    }

    /** "Last time: 55 kg, 10 / 9 / 8", or null when there is nothing to compare with. */
    static String lastTime(Context context, Exercise exercise, TargetBasis basis) {
        if (basis == null) {
            return null;
        }
        String reps = reps(basis, " / ");
        return context.getString(R.string.last_time, exercise.isWeighted() && basis.weight > 0
                ? context.getString(R.string.weight_then_reps, weight(context, basis.weight), reps) : reps);
    }

    /** A replacement or a line of an own plan without a weight: "as written" would explain nothing. */
    private static boolean missesWeight(Exercise exercise, Prescription target) {
        return exercise.isWeighted() && target.getWeight() <= 0;
    }

    private static String withoutNumbers(Context context, Prescription.Reason reason) {
        switch (reason) {
            case FIRST_TIME:
                return context.getString(R.string.why_first_time);
            case ESTIMATED_START:
                return context.getString(R.string.why_estimate);
            case SIMILAR_START:
                return context.getString(R.string.why_similar_start);
            case MAXED_OUT:
                return context.getString(R.string.why_maxed_out);
            case AS_WRITTEN:
                return context.getString(R.string.why_as_written);
            case LIGHT_DAY:
                return context.getString(R.string.why_light_day);
            case PLANNED_EASY_WEEK:
                return context.getString(R.string.why_easy_week);
            default:
                return reason(context, reason);
        }
    }

    /** Everything behind the target, for the sheet that opens after a tap on the reason. */
    public static String explanation(Context context, WorkoutRow row) {
        String text = row.target.getReason() == Prescription.Reason.AS_WRITTEN && missesWeight(row.exercise, row.target)
                ? context.getString(R.string.why_no_weight) : reason(context, row.target.getReason());
        if (row.basis != null) {
            text += "\n\n" + context.getString(R.string.why_last_time, Formats.date(row.basis.dateMillis),
                    sets(context, row.exercise, row.basis));
        }
        return text + "\n\n" + details(context, row.target);
    }

    private static String sets(Context context, Exercise exercise, TargetBasis basis) {
        String reps = reps(basis, ", ");
        return exercise.isWeighted() ? context.getString(R.string.weight_by_reps, weight(context, basis.weight), reps)
                : reps.toString();
    }

    private static String reps(TargetBasis basis, String between) {
        StringBuilder reps = new StringBuilder();
        for (int count : basis.reps) {
            reps.append(reps.length() == 0 ? "" : between).append(count);
        }
        return reps.toString();
    }

    private static String weight(Context context, double kilograms) {
        return Formats.weight(WeightUnits.display(kilograms)) + " " + WeightUnits.unit();
    }

    /** A short sentence that explains why the engine chose this target. */
    public static String reason(Context context, Prescription.Reason reason) {
        switch (reason) {
            case FIRST_TIME:
                return context.getString(R.string.reason_first_time);
            case ESTIMATED_START:
                return context.getString(R.string.reason_estimated_start);
            case SIMILAR_START:
                return context.getString(R.string.reason_similar_start);
            case ADD_REPS:
                return context.getString(R.string.reason_add_reps);
            case INCREASE_WEIGHT:
                return context.getString(R.string.reason_increase_weight);
            case TOO_HEAVY:
                return context.getString(R.string.reason_too_heavy);
            case HOLD:
                return context.getString(R.string.reason_hold);
            case MAXED_OUT:
                return context.getString(R.string.reason_maxed_out);
            case DELOAD:
                return context.getString(R.string.reason_deload);
            case AFTER_DELOAD:
                return context.getString(R.string.reason_after_deload);
            case AS_WRITTEN:
                return context.getString(R.string.reason_as_written);
            case PLANNED_EASY_WEEK:
                return context.getString(R.string.reason_easy_week);
            default:
                return context.getString(R.string.reason_light_day);
        }
    }

    private static String sets(Context context, Prescription target) {
        return Formats.count(context, R.plurals.planned_sets, target.getSets());
    }

    private static String reps(Context context, Prescription target) {
        return Formats.count(context, R.plurals.rd_reps, target.getReps());
    }
}
