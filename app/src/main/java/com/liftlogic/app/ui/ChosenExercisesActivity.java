package com.liftlogic.app.ui;

import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.LinearLayout;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import com.liftlogic.app.R;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.data.AppData;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** A list of exercises the user picks from the library: the ones in focus, or the ones never to suggest. */
public final class ChosenExercisesActivity extends ProfilePage {
    private static final String EXTRA_NEVER = "never";
    private static final String STRENGTH = "STRENGTH";
    /** The same order as the choices on the screen. The first one takes the exercise off the list. */
    private static final String[] FOCUS = {"", STRENGTH, "HYPERTROPHY"};

    private final ActivityResultLauncher<Intent> library = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> add(ExerciseLibraryActivity.idsOf(result.getData())));

    static Intent focus(Context context) {
        return new Intent(context, ChosenExercisesActivity.class);
    }

    static Intent never(Context context) {
        return focus(context).putExtra(EXTRA_NEVER, true);
    }

    private boolean isNever() {
        return getIntent().getBooleanExtra(EXTRA_NEVER, false);
    }

    @Override
    int title() {
        return isNever() ? R.string.ux_exercise_exclusions : R.string.ux_lift_priorities;
    }

    @Override
    void draw(LinearLayout content) {
        UserProfile profile = AppData.get().getProfile();
        List<String> ids = new ArrayList<>(isNever() ? profile.getExcludedExercises()
                : profile.getLiftGoals().keySet());
        content.addView(PageUi.text(this, getString(isNever() ? R.string.plan_never_note : R.string.plan_focus_note),
                R.style.Text_Secondary));
        if (!ids.isEmpty()) {
            LinearLayout group = Rows.nextGroup(content);
            for (String id : ids) {
                addRow(group, profile, id);
            }
        }
        View add = PageUi.action(this, getString(R.string.ux_add_exclusion), true, () -> library.launch(
                ExerciseLibraryActivity.several(this, title(), ids, R.string.library_chosen)));
        ((LinearLayout.LayoutParams) add.getLayoutParams()).topMargin = PageUi.dp(this, 16);
        content.addView(add);
    }

    private void addRow(LinearLayout group, UserProfile profile, String id) {
        Exercise exercise = ExerciseCatalog.byId(id);
        if (exercise == null) {
            Rows.add(group, 0, id, getString(R.string.plan_never_remove), null, () -> remove(profile, id));
        } else if (isNever()) {
            View row = ExerciseRows.add(group, exercise, ExerciseRows.meta(this, exercise), R.drawable.ic_close,
                    () -> remove(profile, id));
            Spoken.clickLabel(row, R.string.plan_never_remove);
        } else {
            String[] labels = getResources().getStringArray(R.array.priority_choices);
            int current = Math.max(1, Arrays.asList(FOCUS).indexOf(profile.getLiftGoals().get(id)));
            ExerciseRows.add(group, exercise, labels[current], R.drawable.ic_chevron_right, () -> ChoiceSheet.show(this,
                    ExerciseWords.name(this, exercise), null, labels, null, current, 0, chosen -> {
                        if (chosen == 0) {
                            remove(profile, id);
                        } else {
                            profile.getLiftGoals().put(id, FOCUS[chosen]);
                            store();
                        }
                    }));
        }
    }

    private void remove(UserProfile profile, String id) {
        String goal = profile.getLiftGoals().get(id);
        int place = profile.getExcludedExercises().indexOf(id);
        if (isNever()) {
            profile.getExcludedExercises().remove(id);
        } else {
            profile.getLiftGoals().remove(id);
        }
        store();
        Feedback.undo(this, getString(R.string.list_removed), () -> {
            // Asked again: a sync may have replaced the profile since.
            UserProfile now = AppData.get().getProfile();
            if (!isNever()) {
                now.getLiftGoals().put(id, goal);
            } else if (!now.getExcludedExercises().contains(id)) {
                now.getExcludedExercises().add(Math.min(place, now.getExcludedExercises().size()), id);
            }
            store();
        });
    }

    private void add(List<String> chosen) {
        UserProfile profile = AppData.get().getProfile();
        if (chosen.isEmpty() || profile == null) {
            return;
        }
        for (String id : chosen) {
            if (!isNever()) {
                profile.getLiftGoals().putIfAbsent(id, STRENGTH);
            } else if (!profile.getExcludedExercises().contains(id)) {
                profile.getExcludedExercises().add(id);
            }
        }
        store();
    }

    private void store() {
        AppData.get().saveProfile();
        redraw();
    }
}
