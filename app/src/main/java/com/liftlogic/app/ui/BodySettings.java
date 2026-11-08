package com.liftlogic.app.ui;

import android.widget.LinearLayout;

import androidx.annotation.Nullable;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.liftlogic.app.R;
import com.liftlogic.app.core.body.BodyMetric;
import com.liftlogic.app.core.body.Measurement;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.body.BodyRepository;

import java.util.ArrayList;
import java.util.List;

/** "More" under Progress > Body: what is measured, in which units, from where, and what else uses the weight. */
final class BodySettings {
    private static final double SAME_WEIGHT = 0.05;

    private final BaseActivity activity;
    private final Runnable changed;
    private boolean open;

    BodySettings(BaseActivity activity, Runnable changed) {
        this.activity = activity;
        this.changed = changed;
    }

    /** @param latest the newest reading when the screen shows the weight, or null */
    void add(LinearLayout root, BodyRepository repository, @Nullable Measurement latest) {
        if (!open) {
            PageUi.more(root, () -> {
                open = true;
                changed.run();
            });
            return;
        }
        LinearLayout group = Rows.nextGroup(root);
        Rows.add(group, 0, activity.getString(R.string.bx_follow), null, null, () -> chooseFollowed(repository));
        boolean onToday = repository.weightOnToday();
        Rows.add(group, 0, activity.getString(R.string.bx_show_on_today), null,
                activity.getString(onToday ? R.string.bx_on : R.string.bx_off), () -> {
                    repository.setWeightOnToday(!onToday);
                    changed.run();
                });
        addWeightForFood(group, latest);
        Rows.add(group, 0, activity.getString(R.string.bx_units_row), null,
                BodyText.unit(BodyMetric.WEIGHT) + " · " + BodyText.unit(BodyMetric.WAIST),
                () -> chooseUnits(activity, changed));
        Rows.add(group, 0, activity.getString(R.string.bx_import_scale), null,
                repository.scaleImportEnabled() ? activity.getString(R.string.bx_on) : null, () -> activity.startActivity(
                        SourceActivity.of(activity, "scale")));
    }

    /** The weight behind the food targets is a setting, not a reading, so it never becomes a point of the chart. */
    private void addWeightForFood(LinearLayout group, @Nullable Measurement latest) {
        UserProfile profile = AppData.get().getProfile();
        if (profile.getWeightKg() <= 0) {
            return;
        }
        boolean differs = latest != null && Math.abs(latest.value - profile.getWeightKg()) >= SAME_WEIGHT;
        String date = profile.getWeightUpdatedAt() > 0
                ? activity.getString(R.string.bx_profile_dated, Formats.date(profile.getWeightUpdatedAt()))
                : activity.getString(R.string.bx_profile_undated);
        Rows.add(group, 0, activity.getString(R.string.body_food_weight), date,
                BodyText.value(activity, BodyMetric.WEIGHT, profile.getWeightKg()),
                differs ? () -> askToUse(profile, latest) : null);
    }

    private void askToUse(UserProfile profile, Measurement latest) {
        String newest = BodyText.value(activity, BodyMetric.WEIGHT, latest.value);
        new MaterialAlertDialogBuilder(activity).setTitle(activity.getString(R.string.bx_use_for_estimates, newest))
                .setMessage(activity.getString(R.string.bx_use_for_estimates_text,
                        BodyText.value(activity, BodyMetric.WEIGHT, profile.getWeightKg()), newest))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.ok, (dialog, which) -> {
                    // Only the estimate input changes; saved custom targets and old workouts stay.
                    profile.setWeightKg(latest.value);
                    profile.setWeightUpdatedAt(latest.takenAtMillis);
                    AppData.get().saveProfile();
                    Feedback.show(activity, Feedback.Kind.SAVED, R.string.bx_profile_updated);
                    changed.run();
                }).show();
    }

    private void chooseFollowed(BodyRepository repository) {
        BodyMetric[] all = BodyMetric.values();
        String[] names = new String[all.length];
        boolean[] checked = new boolean[all.length];
        List<BodyMetric> followed = repository.followed();
        for (int i = 0; i < all.length; i++) {
            names[i] = BodyText.name(activity, all[i]);
            checked[i] = followed.contains(all[i]);
        }
        new MaterialAlertDialogBuilder(activity).setTitle(R.string.bx_follow_title)
                .setMultiChoiceItems(names, checked, (dialog, which, isChecked) -> checked[which] = isChecked)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.ok, (dialog, which) -> {
                    List<BodyMetric> chosen = new ArrayList<>();
                    for (int i = 0; i < all.length; i++) {
                        if (checked[i]) {
                            chosen.add(all[i]);
                        }
                    }
                    repository.setFollowed(chosen);
                    changed.run();
                }).show();
    }

    static void chooseUnits(BaseActivity activity, Runnable changed) {
        String kilograms = AppLanguage.unit("kg") + " · ";
        String pound = AppLanguage.unit("lb") + " · ";
        String centimetres = AppLanguage.unit("cm");
        String inch = AppLanguage.unit("in");
        String[] options = {kilograms + centimetres, pound + inch, kilograms + inch, pound + centimetres};
        boolean pounds = BodyText.pounds();
        boolean inches = BodyText.inches();
        int current = !pounds && !inches ? 0 : pounds && inches ? 1 : !pounds ? 2 : 3;
        ChoiceSheet.show(activity, activity.getString(R.string.bx_units_row), null, options, null, current, 0,
                which -> {
                    AppSettings.setUnits(which == 1 || which == 3, which == 1 || which == 2);
                    changed.run();
                });
    }
}
