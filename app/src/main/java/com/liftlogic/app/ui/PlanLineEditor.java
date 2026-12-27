package com.liftlogic.app.ui;

import android.widget.LinearLayout;

import androidx.annotation.StringRes;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.RestPolicy;
import com.liftlogic.app.core.engine.Supersets;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.Prefs;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleConsumer;
import java.util.function.IntSupplier;

/** The numbers of one exercise of a plan day: minus and plus in place, the rare ones behind "More". */
final class PlanLineEditor {
    private static final int MAX_SETS = 100;
    private static final int MAX_REPS = 1000;
    private static final int MAX_WEIGHT = 5000;
    private static final int MAX_RIR = 5;
    static final int REST_STEP = 15;
    static final int MAX_REST = 3600;

    private final PlanDayActivity screen;
    private final DayPlan day;
    private final PlannedExercise line;
    private final Exercise exercise;
    private final UserProfile profile;
    private final List<StepRow> rows = new ArrayList<>();

    PlanLineEditor(PlanDayActivity screen, DayPlan day, PlannedExercise line) {
        this.screen = screen;
        this.day = day;
        this.line = line;
        exercise = ExerciseCatalog.byId(line.getExerciseId());
        profile = AppData.get().getProfile();
    }

    private String text(@StringRes int id) {
        return screen.getString(id);
    }

    private void changed() {
        for (StepRow row : rows) {
            row.refresh();
        }
        screen.edited();
    }

    /** Sets, reps and rest. */
    void addMain(LinearLayout parent) {
        StepRow sets = new StepRow(parent, text(R.string.ux_sets), () -> String.valueOf(line.getSets()), step -> {
            line.setSets(limit(line.getSets() + step, 1, MAX_SETS));
            changed();
        });
        typed(sets, R.string.ux_sets, () -> line.getSets(), 1, MAX_SETS, number -> line.setSets((int) number));
        StepRow reps = new StepRow(parent, text(R.string.set_reps_label), () -> PlanWords.range(screen, line),
                this::moveRange);
        reps.onValue(R.string.plan_exact_reps, screen::openMore);
        StepRow rest = new StepRow(parent, text(R.string.plan_rest), () -> PlanWords.rest(screen, rest()), step -> {
            line.setRestOverrideSeconds(limit(rest() + step * REST_STEP, 0, MAX_REST));
            changed();
        }).say(() -> PlanWords.restSpoken(screen, rest()));
        typed(rest, R.string.ux_exercise_rest_seconds_0_means_no_rest, this::rest, 0, MAX_REST,
                number -> line.setRestOverrideSeconds((int) number));
        rows.add(sets);
        rows.add(reps);
        rows.add(rest);
    }

    private int rest() {
        return RestPolicy.seconds(line, day, profile, new Prefs(screen).getRestSeconds());
    }

    /** Both ends of the range go up or down together. */
    private void moveRange(int step) {
        int low = PlanWords.lowest(line);
        int high = PlanWords.highest(line);
        if (low + step >= 1 && high + step <= MAX_REPS) {
            setRange(low + step, high + step);
        }
    }

    private void setRange(int low, int high) {
        line.setRepsMin(low);
        line.setRepsMax(high);
        changed();
    }

    /** What few people change: each end of the range, the weight of the plan, the reps left, supersets. */
    void addMore(LinearLayout parent, int index) {
        rows.add(new StepRow(parent, text(R.string.ux_minimum_reps), () -> String.valueOf(PlanWords.lowest(line)),
                step -> {
                    int low = limit(PlanWords.lowest(line) + step, 1, MAX_REPS);
                    setRange(low, Math.max(low, PlanWords.highest(line)));
                }));
        rows.add(new StepRow(parent, text(R.string.ux_maximum_reps), () -> String.valueOf(PlanWords.highest(line)),
                step -> setRange(PlanWords.lowest(line),
                        limit(PlanWords.highest(line) + step, Math.max(1, PlanWords.lowest(line)), MAX_REPS))));
        if (exercise == null || exercise.isWeighted()) {
            addWeight(parent);
        }
        StepRow left = new StepRow(parent, text(R.string.ux_rir), () -> line.getRir() < 0 ? text(R.string.no_value)
                : String.valueOf(line.getRir()), step -> {
                    line.setRir(limit(line.getRir() + step, -1, MAX_RIR));
                    changed();
                });
        left.hint(text(R.string.plan_reps_left_hint)).say(() -> line.getRir() < 0
                ? text(R.string.ux_not_prescribed) : TargetText.repsLeft(screen, line.getRir()));
        rows.add(left);
        LinearLayout group = Rows.nextGroup(parent);
        addSuperset(group, index);
        if (line.getRestOverrideSeconds() != null || line.getRestSeconds() > 0) {
            Rows.add(group, R.drawable.ic_timer, text(R.string.ux_use_inherited_rest), null, null, () -> {
                line.setRestOverrideSeconds(null);
                line.setRestSeconds(0);
                changed();
                screen.redraw();
            });
        }
        if (exercise != null) {
            Rows.add(group, R.drawable.ic_progress, text(R.string.plan_results), null, null, () -> screen.startActivity(
                    ExerciseDetailActivity.intent(screen, exercise.getId(), ExerciseDetailActivity.ENTRY_PROGRESS)));
        }
    }

    private void addWeight(LinearLayout parent) {
        double step = exercise == null ? 0 : exercise.weightStep(AppData.get().gyms().forTraining());
        StepRow weight = new StepRow(parent, text(profile.planLocked() ? R.string.plan_weight_name_fixed
                : R.string.plan_weight_name), () -> line.getWeight() <= 0 ? text(R.string.plan_weight_auto)
                : Formats.weight(WeightUnits.display(line.getWeight())) + " " + WeightUnits.unit(), direction -> {
                    line.setWeight(Math.max(0, Math.min(MAX_WEIGHT, line.getWeight()
                            + direction * Math.max(.5, step))));
                    changed();
                });
        weight.hint(text(profile.planLocked() ? R.string.plan_weight_fixed_hint : R.string.plan_weight_hint));
        weight.onValue(R.string.set_change_spoken, () -> NumberDialog.ask(screen,
                screen.getString(R.string.ux_weight_unit, WeightUnits.unit()),
                Formats.weight(WeightUnits.display(line.getWeight())), 0, MAX_WEIGHT, number -> {
                    line.setWeight(WeightUnits.fromInput(number, line.getWeight()));
                    changed();
                }));
        rows.add(weight);
    }

    private void addSuperset(LinearLayout group, int index) {
        List<PlannedExercise> lines = day.getExercises();
        if (Supersets.canLink(lines, index)) {
            Rows.add(group, R.drawable.ic_link, screen.getString(R.string.superset_with,
                    PlanWords.name(screen, lines.get(index + 1))), text(R.string.superset_what), null, () -> {
                        Supersets.link(lines, index);
                        changed();
                        screen.redraw();
                    });
        }
        if (Supersets.round(lines, index).size() > 1) {
            Rows.add(group, R.drawable.ic_link, text(R.string.superset_unlink), null, null, () -> {
                Supersets.unlink(lines, index);
                changed();
                screen.redraw();
            });
        }
    }

    private void typed(StepRow row, @StringRes int question, IntSupplier now, int min, int max, DoubleConsumer save) {
        row.onValue(R.string.set_change_spoken, () -> NumberDialog.ask(screen, text(question),
                String.valueOf(now.getAsInt()), min, max, number -> {
                    save.accept(number);
                    changed();
                }));
    }

    private static int limit(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
