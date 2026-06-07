package com.liftlogic.app.ui;

import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.StringRes;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleEventObserver;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.RestClock;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.RestStore;

/** The sheet that changes the running rest: for now, for this exercise today, or in the plan. */
public final class RestEditor {
    private static final int MAX_SECONDS = 7200;
    private static final int STEP_SECONDS = 15;
    private static final int TICK_MILLIS = 500;

    private final BaseActivity activity;
    private final Workout workout;
    private final RestStore store;
    private final RestClock clock;
    private final BottomSheetDialog sheet;
    private TextView remaining;
    private MaterialButton pause;
    private EditText duration;

    private RestEditor(BaseActivity activity, Workout workout, RestStore store, RestClock clock) {
        this.activity = activity;
        this.workout = workout;
        this.store = store;
        this.clock = clock;
        sheet = new BottomSheetDialog(activity);
    }

    public static void show(BaseActivity activity, Workout workout) {
        RestStore store = new RestStore(activity);
        RestClock clock = store.read();
        if (clock != null && workout.getId().equals(clock.sessionId)) {
            new RestEditor(activity, workout, store, clock).open();
        }
    }

    private void open() {
        LinearLayout body = PageUi.column(activity);
        int pad = PageUi.dp(activity, 20);
        body.setPadding(pad, pad, pad, pad);
        body.addView(PageUi.text(activity, activity.getString(R.string.ux_current_rest), R.style.Text_Section));
        remaining = PageUi.text(activity, "", R.style.Text_Metric);
        remaining.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_NONE);
        body.addView(remaining);
        body.addView(PageUi.text(activity, activity.getString(R.string.ux_current_rest_scope), R.style.Text_Secondary));
        addSteps(body);
        pause = action(R.string.ux_pause_resume, false, store::toggle);
        body.addView(pause);
        addExactTime(body);
        LinearLayout dismissal = new LinearLayout(activity);
        dismissal.addView(action(R.string.ux_skip_rest, false, () -> {
            store.clear();
            sheet.dismiss();
        }), half());
        dismissal.addView(action(R.string.ux_close, false, sheet::dismiss), half());
        body.addView(dismissal);
        body.addView(action(R.string.ux_save_to_plan, false, this::askToSaveInPlan));

        ScrollView scroll = new ScrollView(activity);
        scroll.addView(body);
        Sheets.fill(sheet, scroll);
        sheet.show();
        sheet.getBehavior().setMaxWidth(PageUi.dp(activity, 600));
        sheet.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        keepTime();
    }

    private void addSteps(LinearLayout body) {
        LinearLayout increments = new LinearLayout(activity);
        LinearLayout.LayoutParams pair = half();
        pair.setMarginEnd(PageUi.dp(activity, 4));
        increments.addView(action(R.string.ux_plus_15, false, () -> store.adjust(STEP_SECONDS)), pair);
        increments.addView(action(R.string.ux_minus_15, false, () -> store.adjust(-STEP_SECONDS)), half());
        body.addView(increments);
    }

    private void addExactTime(LinearLayout body) {
        LinearLayout exact = new LinearLayout(activity);
        exact.setGravity(Gravity.CENTER_VERTICAL);
        exact.addView(PageUi.text(activity, activity.getString(R.string.ux_total_seconds), R.style.Text_Secondary), half());
        duration = new EditText(activity);
        duration.setInputType(InputType.TYPE_CLASS_NUMBER);
        duration.setHint(R.string.ux_total_seconds);
        duration.setText(String.valueOf(clock.total / 1000));
        duration.setMinHeight(PageUi.dp(activity, 48));
        exact.addView(duration, new LinearLayout.LayoutParams(PageUi.dp(activity, 96), -2));
        body.addView(exact);
        CheckBox today = new CheckBox(activity);
        today.setText(R.string.ux_exercise_today);
        today.setMinHeight(PageUi.dp(activity, 48));
        body.addView(today);
        body.addView(action(R.string.ux_apply_duration, true, () -> {
            Integer seconds = typedSeconds();
            if (seconds == null) {
                return;
            }
            store.duration(seconds);
            if (today.isChecked()) {
                workout.getRestOverrides().put(clock.exerciseId, seconds);
                AppData.get().saveWorkout(workout);
            }
            sheet.dismiss();
        }));
    }

    /** The typed time, or null after showing what is wrong with it. */
    private Integer typedSeconds() {
        try {
            int seconds = Integer.parseInt(duration.getText().toString());
            if (seconds >= 0 && seconds <= MAX_SECONDS) {
                return seconds;
            }
        } catch (NumberFormatException notANumber) {
            // The same message as for a number out of range.
        }
        duration.setError(activity.getString(R.string.ux_invalid_duration));
        return null;
    }

    private void askToSaveInPlan() {
        UserProfile profile = AppData.get().getProfile();
        int index = workout.getPlanIndex();
        if (index < 0 || index >= profile.getPlan().size() || workout.getPlanRevision() != profile.getPlanRevision()) {
            activity.showMessage(R.string.ux_plan_changed);
            return;
        }
        Integer seconds = typedSeconds();
        if (seconds == null) {
            return;
        }
        new MaterialAlertDialogBuilder(activity).setTitle(R.string.ux_save_to_plan)
                .setMessage(R.string.ux_template_scope).setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, (d, w) -> {
                    for (PlannedExercise line : profile.getPlan().get(index).getExercises()) {
                        if (clock.exerciseId.equals(line.getExerciseId())) {
                            line.setRestOverrideSeconds(seconds);
                            break;
                        }
                    }
                    AppData.get().saveProfile();
                    sheet.dismiss();
                }).show();
    }

    /** The time runs while the sheet is open, and the sheet does not outlive the screen. */
    private void keepTime() {
        Handler handler = new Handler(Looper.getMainLooper());
        handler.post(new Runnable() {
            @Override
            public void run() {
                showTime();
                handler.postDelayed(this, TICK_MILLIS);
            }
        });
        LifecycleEventObserver observer = (source, event) -> {
            if (event == Lifecycle.Event.ON_DESTROY) {
                sheet.dismiss();
            }
        };
        activity.getLifecycle().addObserver(observer);
        sheet.setOnDismissListener(d -> {
            handler.removeCallbacksAndMessages(null);
            activity.getLifecycle().removeObserver(observer);
        });
    }

    private void showTime() {
        RestClock now = store.read();
        boolean paused = now != null && now.paused;
        String label = Formats.clock((int) Math.ceil(store.left(now) / 1000.0))
                + (paused ? activity.getString(R.string.ux_paused) : "");
        if (!remaining.getText().toString().equals(label)) {
            remaining.setText(label);
        }
        pause.setText(paused ? R.string.ux_resume_rest : R.string.ux_pause_rest);
    }

    private MaterialButton action(@StringRes int text, boolean primary, Runnable run) {
        return PageUi.action(activity, activity.getString(text), primary, run);
    }

    private static LinearLayout.LayoutParams half() {
        return new LinearLayout.LayoutParams(0, -2, 1);
    }
}
