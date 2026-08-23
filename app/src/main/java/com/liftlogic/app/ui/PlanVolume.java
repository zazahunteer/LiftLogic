package com.liftlogic.app.ui;

import android.app.Activity;
import android.text.TextUtils;
import android.widget.LinearLayout;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.PlanCoverage;
import com.liftlogic.app.core.engine.VolumeCalculator;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.data.AppData;

import java.util.ArrayList;
import java.util.List;

/** The "Weekly volume" row of the plan: which muscles get too little work and what would help. */
final class PlanVolume {

    /** More names than this do not fit into one line. */
    private static final int MOST_NAMES = 3;

    private PlanVolume() {
    }

    static void addRow(BaseActivity activity, LinearLayout group, Runnable planChanged) {
        UserProfile profile = AppData.get().getProfile();
        PlanCoverage coverage = PlanCoverage.of(profile.getPlan(), profile);
        int all = MuscleGroup.values().length;
        int missing = coverage.missing().size();
        String subtitle = missing == 0 ? activity.getString(R.string.volume_all_covered)
                : missing > MOST_NAMES ? activity.getString(R.string.volume_low_many)
                : activity.getString(R.string.volume_low, Labels.names(activity, coverage.missing()));
        Rows.add(group, 0, activity.getString(R.string.volume_title), subtitle,
                activity.getString(R.string.volume_covered, all - missing, all),
                () -> open(activity, profile, coverage, planChanged));
    }

    private static void open(BaseActivity activity, UserProfile profile, PlanCoverage coverage, Runnable planChanged) {
        String details = details(activity, profile, coverage);
        // Only a plan the app has built may be built again. A plan of the user stays as it is.
        List<PlanCoverage.Option> options = profile.planModeValue() == UserProfile.PlanMode.GENERATED
                ? PlanCoverage.options(profile, AppData.get().gyms().forTraining(), coverage) : new ArrayList<>();
        if (options.isEmpty()) {
            new MaterialAlertDialogBuilder(activity).setTitle(R.string.volume_title).setMessage(details)
                    .setPositiveButton(R.string.ok, null).show();
            return;
        }
        String[] labels = new String[options.size()];
        String[] effects = new String[options.size()];
        int all = MuscleGroup.values().length;
        for (int i = 0; i < labels.length; i++) {
            labels[i] = label(activity, options.get(i));
            effects[i] = activity.getString(R.string.volume_option_effect, all - options.get(i).missing, all);
        }
        ChoiceSheet.show(activity, activity.getString(R.string.volume_title),
                details + "\n\n" + activity.getString(R.string.volume_options), labels, effects, -1,
                R.string.plan_see_changes, chosen -> PlanCompareSheet.show(activity,
                        options.get(chosen).applyTo(profile), rebuilt -> {
                            planChanged.run();
                            activity.showMessage(rebuilt ? R.string.plan_updated : R.string.bx_saved);
                        }));
    }

    private static String details(Activity activity, UserProfile profile, PlanCoverage coverage) {
        if (coverage.missing().isEmpty()) {
            return activity.getString(R.string.volume_all_covered_detail);
        }
        StringBuilder text = new StringBuilder(activity.getString(R.string.volume_low_detail));
        for (MuscleGroup muscle : coverage.missing()) {
            text.append('\n').append(activity.getString(R.string.volume_line, Labels.of(activity, muscle),
                    Formats.weight(coverage.sets(muscle)), VolumeCalculator.targetFor(muscle, profile).min));
        }
        return text.toString();
    }

    private static String label(Activity activity, PlanCoverage.Option option) {
        List<String> parts = new ArrayList<>();
        if (option.extraExercises > 0) {
            parts.add(activity.getResources().getQuantityString(R.plurals.volume_more_exercises,
                    option.extraExercises, option.extraExercises));
        }
        if (option.extraMinutes > 0) {
            parts.add(activity.getString(R.string.volume_more_minutes, option.extraMinutes));
        }
        if (option.extraDay > 0) {
            parts.add(activity.getString(R.string.volume_more_day,
                    activity.getResources().getStringArray(R.array.day_names)[option.extraDay - 1]));
        }
        return TextUtils.join(", ", parts);
    }
}
