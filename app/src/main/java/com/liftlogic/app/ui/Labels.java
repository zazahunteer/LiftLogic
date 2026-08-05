package com.liftlogic.app.ui;

import android.content.Context;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.ExerciseFit;
import com.liftlogic.app.core.model.BodyGroup;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Equipment;
import com.liftlogic.app.core.model.LoadConvention;
import com.liftlogic.app.core.model.MovementPattern;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.MuscleRegion;

import java.time.DayOfWeek;
import java.util.Collection;

/**
 * The names of muscles, movements and equipment in the language of the app. The labels inside {@code core}
 * are English: they go to the AI coach and into saved plans. The arrays follow the order of the constants,
 * and LanguageTest compares them.
 */
public final class Labels {

    private Labels() {
    }

    private static String at(Context context, int array, Enum<?> item) {
        return context.getResources().getStringArray(array)[item.ordinal()];
    }

    public static String of(Context context, MuscleGroup muscle) {
        return at(context, R.array.label_muscles, muscle);
    }

    static String of(Context context, MuscleRegion region) {
        return at(context, R.array.label_regions, region);
    }

    static String of(Context context, MovementPattern pattern) {
        return at(context, R.array.label_patterns, pattern);
    }

    static String of(Context context, Equipment equipment) {
        return at(context, R.array.label_equipment, equipment);
    }

    static String of(Context context, LoadConvention load) {
        return at(context, R.array.label_loads, load);
    }

    /** "Quads, Glutes, Chest" */
    public static String names(Context context, Collection<MuscleGroup> muscles) {
        StringBuilder text = new StringBuilder();
        for (MuscleGroup muscle : muscles) {
            text.append(text.length() == 0 ? "" : ", ").append(of(context, muscle));
        }
        return text.toString();
    }

    /** The same label inside a sentence. */
    static String small(String label) {
        return label.toLowerCase(AppLanguage.locale());
    }

    /** Why this exercise fits a slot, or what is different: "Same hip hinge pattern". */
    static String of(Context context, ExerciseFit.Note note) {
        switch (note.kind) {
            case SAME_PATTERN:
                return context.getString(R.string.fit_same_pattern, small(of(context, note.pattern)));
            case OTHER_PATTERN:
                return context.getString(R.string.fit_other_pattern, of(context, note.pattern),
                        small(of(context, note.insteadOf)));
            case SAME_TARGET:
                return context.getString(R.string.fit_same_target, small(of(context, note.region)));
            case HELPER_ONLY:
                return context.getString(R.string.fit_helper_only, of(context, note.region));
            case OTHER_TARGET:
                return context.getString(R.string.fit_other_target);
            case MULTI_JOINT:
                return context.getString(R.string.fit_multi_joint);
            case SINGLE_JOINT:
                return context.getString(R.string.fit_single_joint);
            case OTHER_LOAD:
                return context.getString(R.string.fit_other_load, small(of(context, note.load)));
            case ONE_SIDE:
                return context.getString(R.string.fit_one_side);
            case BOTH_SIDES:
                return context.getString(R.string.fit_both_sides);
            default:
                return context.getString(R.string.fit_uses, small(of(context, note.equipment)));
        }
    }

    /**
     * The title of a plan day. The plan keeps the English one it was made with ("Upper body A", or the list
     * of muscles in older plans); a title typed by the user is shown as it is.
     */
    static String dayTitle(Context context, String title) {
        if (title == null || title.isEmpty()) {
            return title;
        }
        String[] kinds = context.getResources().getStringArray(R.array.label_days);
        for (DayPlan.Kind kind : DayPlan.Kind.values()) {
            String rest = title.startsWith(kind.getLabel()) ? title.substring(kind.getLabel().length()) : null;
            if (rest != null && (rest.isEmpty() || rest.matches(" [A-Z]"))) {
                return kinds[kind.ordinal()] + rest;
            }
        }
        StringBuilder muscles = new StringBuilder();
        for (String part : title.split(", ")) {
            MuscleGroup muscle = muscle(part);
            if (muscle == null) {
                return title;
            }
            muscles.append(muscles.length() == 0 ? "" : ", ").append(of(context, muscle));
        }
        return muscles.toString();
    }

    static String of(Context context, BodyGroup group) {
        int[] names = {R.string.gx_group_chest, R.string.gx_group_back, R.string.gx_group_shoulders,
                R.string.gx_group_legs, R.string.gx_group_arms, R.string.gx_group_core};
        return context.getString(names[group.ordinal()]);
    }

    /** The name of a day above a narrow column: "M", "Пн". */
    static String shortest(Context context, DayOfWeek day) {
        return context.getResources().getStringArray(R.array.day_letters)[day.getValue() - 1];
    }

    private static MuscleGroup muscle(String label) {
        for (MuscleGroup muscle : MuscleGroup.values()) {
            if (muscle.getLabel().equals(label)) {
                return muscle;
            }
        }
        return null;
    }
}
