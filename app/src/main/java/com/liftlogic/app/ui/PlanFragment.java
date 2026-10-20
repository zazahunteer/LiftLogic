package com.liftlogic.app.ui;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.fragment.app.Fragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import com.liftlogic.app.R;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.PlanStore;

import java.util.List;

/**
 * The second tab: the days of the plan. One tap opens a day, where everything about it can be changed.
 * Under the days are the week by muscle, the exercise library and the settings of the plan.
 */
public class PlanFragment extends Fragment {
    private LinearLayout days;
    private LinearLayout rows;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_plan, container, false);
        days = view.findViewById(R.id.planDays);
        rows = view.findViewById(R.id.planRows);
        view.findViewById(R.id.goToday).setOnClickListener(button -> startActivity(
                FirstPlanActivity.intent(requireContext(), false)));
        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (!isHidden()) {
            render();
        }
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden && isResumed()) {
            render();
        }
    }

    private void render() {
        UserProfile profile = AppData.get().getProfile();
        ((HeaderHost) requireActivity()).setHeader(getString(R.string.tab_plan), null);
        requireView().findViewById(R.id.planEmpty).setVisibility(profile.hasPlan() ? View.GONE : View.VISIBLE);
        days.removeAllViews();
        rows.removeAllViews();
        if (profile.hasPlan()) {
            addDays(profile);
        }
        addRows(profile);
    }

    private void addDays(UserProfile profile) {
        // The running workout and the next day of the cycle are different facts, each with its own label.
        Workout active = AppData.get().activeWorkout();
        int running = active != null && active.getPlanRevision() == profile.getPlanRevision()
                ? active.getPlanIndex() : -1;
        List<DayPlan> plan = profile.getPlan();
        int next = Math.floorMod(profile.getNextPlanIndex(), plan.size());
        for (int i = 0; i < plan.size(); i++) {
            addDay(i, plan.get(i), i == running ? R.string.in_progress_label : i == next ? R.string.plan_next : 0);
        }
    }

    private void addDay(int index, DayPlan day, @StringRes int label) {
        Context context = requireContext();
        View card = getLayoutInflater().inflate(R.layout.item_plan_day, days, false);
        ((TextView) card.findViewById(R.id.dayTitle)).setText(Formats.dayName(context, index, day.getTitle()));
        String muscles = PlanWords.muscles(context, day);
        TextView muscleLine = card.findViewById(R.id.dayMuscles);
        muscleLine.setText(muscles);
        muscleLine.setVisibility(muscles.isEmpty() ? View.GONE : View.VISIBLE);
        ((TextView) card.findViewById(R.id.dayMeta)).setText(PlanWords.size(context, day));
        TextView badge = card.findViewById(R.id.dayBadge);
        badge.setVisibility(label == 0 ? View.GONE : View.VISIBLE);
        if (label != 0) {
            badge.setText(label);
        }
        card.setOnClickListener(tapped -> startActivity(PlanDayActivity.intent(context, index)));
        days.addView(card);
    }

    private void addRows(UserProfile profile) {
        Context context = requireContext();
        LinearLayout group = Rows.group(rows);
        if (profile.hasPlan() && profile.planLocked()) {
            Rows.add(group, 0, getString(R.string.plan_locked_title), getString(R.string.plan_locked_text), null,
                    this::confirmUnlock);
        }
        if (profile.hasPlan()) {
            PlanVolume.addRow((BaseActivity) requireActivity(), group, this::render);
        }
        Rows.add(group, R.drawable.ic_progress, getString(R.string.gx_records), null, null,
                () -> startActivity(RecordsActivity.intent(context)));
        Rows.add(group, R.drawable.ic_search, getString(R.string.gx_library), null,
                Formats.count(context, R.plurals.ux_exercises, ExerciseCatalog.all().size()),
                () -> startActivity(ExerciseLibraryActivity.browse(context)));
        if (profile.hasPlan()) {
            Rows.add(group, R.drawable.ic_calendar, getString(R.string.calendar_add), null, null,
                    () -> CalendarEvent.open((BaseActivity) requireActivity()));
        }
        Rows.add(group, R.drawable.ic_filter, getString(R.string.plan_settings),
                getString(R.string.plan_settings_hint), null,
                () -> startActivity(PlanSettingsActivity.intent(context)));
    }

    /** Older versions locked a plan after any edit, so the user may not know that nothing progresses. */
    private void confirmUnlock() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.plan_unlock_title)
                .setMessage(R.string.plan_unlock_text)
                .setNegativeButton(R.string.plan_unlock_keep, null)
                .setPositiveButton(R.string.plan_unlock, (dialog, which) -> {
                    AppData.get().plans().saveChoice(PlanStore.Choice.MODE,
                            UserProfile.PlanMode.CUSTOM_ADVISED.name(), () -> {
                                if (isAdded()) {
                                    render();
                                    ((BaseActivity) requireActivity()).showMessage(R.string.gx_couldnt_save);
                                }
                            });
                    render();
                })
                .show();
    }
}
