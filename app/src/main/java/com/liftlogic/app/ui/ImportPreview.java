package com.liftlogic.app.ui;

import android.view.View;
import android.widget.LinearLayout;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.liftlogic.app.R;
import com.liftlogic.app.core.imports.HistoryFile;
import com.liftlogic.app.core.imports.HistoryImport;
import com.liftlogic.app.core.model.CustomExercise;
import com.liftlogic.app.core.model.Equipment;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.ui.views.SegmentedView;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** What is inside a chosen file, and the questions that only the user can answer. Nothing is saved from here. */
final class ImportPreview {
    private static final int NEWEST = 3;
    private static final int ACTIONS_GAP_DP = 20;

    interface Host {
        void chooseFile();

        void openLibrary();

        void save(ImportPreview preview);
    }

    private final BaseActivity screen;
    private final LinearLayout content;
    private final HistoryFile file;
    private final Host host;
    private final Map<String, Integer> names;
    /** The name in the file and the id of the exercise it belongs to. */
    private final Map<String, String> chosen;
    /** The names that were recognized without the user. They stay in their own list when they are changed. */
    private final List<String> recognized;
    private final Map<String, CustomExercise> own = new LinkedHashMap<>();
    private HistoryImport.Result result;
    private boolean pounds = WeightUnits.pounds();
    private boolean showsRecognized;
    private String asked;

    ImportPreview(BaseActivity screen, LinearLayout content, HistoryFile file, Host host) {
        this.screen = screen;
        this.content = content;
        this.file = file;
        this.host = host;
        names = HistoryImport.exercises(file);
        chosen = new HashMap<>(HistoryImport.recognise(file));
        recognized = new ArrayList<>(chosen.keySet());
    }

    HistoryImport.Result result() {
        return result;
    }

    /** The own exercises that are really used by the workouts. */
    List<CustomExercise> ownExercises() {
        List<CustomExercise> used = new ArrayList<>();
        for (Map.Entry<String, CustomExercise> entry : own.entrySet()) {
            if (entry.getValue().getId().equals(chosen.get(entry.getKey()))) {
                used.add(entry.getValue());
            }
        }
        return used;
    }

    void show() {
        result = HistoryImport.build(file, chosen, pounds, AppData.get().getWorkouts(), ZoneId.systemDefault());
        content.removeAllViews();
        showSummary();
        if (!file.unitKnown()) {
            askUnit();
        }
        List<String> unknown = new ArrayList<>(names.keySet());
        unknown.removeAll(recognized);
        if (!unknown.isEmpty()) {
            showExercises(R.string.import_unknown, R.string.import_unknown_text, unknown);
        }
        showNewest();
        int count = result.workouts.size();
        if (count > 0) {
            addAction(PageUi.action(screen, Formats.count(screen, R.plurals.import_add, count), true,
                    () -> host.save(this)), PageUi.dp(screen, ACTIONS_GAP_DP));
        }
        addAction(PageUi.action(screen, screen.getString(R.string.import_other_file), false, host::chooseFile),
                PageUi.dp(screen, count > 0 ? ACTIONS_GAP_DP / 4 : ACTIONS_GAP_DP));
        showRecognized();
    }

    private void showSummary() {
        String app = file.app == HistoryFile.App.STRONG ? "Strong" : file.app == HistoryFile.App.HEVY ? "Hevy"
                : file.app == HistoryFile.App.FITNOTES ? "FitNotes" : file.app == HistoryFile.App.LIFTLOGIC ? "LiftLogic" : null;
        Rows.section(content, app == null ? screen.getString(R.string.import_found)
                : screen.getString(R.string.import_found_from, app));
        if (result.workouts.isEmpty()) {
            addText(screen.getString(R.string.import_nothing), R.style.Text_Body);
        } else {
            Workout first = result.workouts.get(0);
            Workout last = result.workouts.get(result.workouts.size() - 1);
            addText(Formats.count(screen, R.plurals.workouts, result.workouts.size()) + " · "
                    + Formats.count(screen, R.plurals.planned_sets, result.sets) + "\n"
                    + ProgressText.dayWithYear(first.getEpochDay()) + " – " + ProgressText.dayWithYear(last.getEpochDay()),
                    R.style.Text_Body);
        }
        if (result.alreadyHere > 0) {
            addText(Formats.count(screen, R.plurals.import_already, result.alreadyHere), R.style.Text_Secondary);
        }
        if (file.leftOut > 0) {
            addText(Formats.count(screen, R.plurals.import_lines, file.leftOut), R.style.Text_Secondary);
        }
    }

    private void addAction(View button, int gap) {
        ((LinearLayout.LayoutParams) button.getLayoutParams()).topMargin = gap;
        content.addView(button);
    }

    private void addText(String text, int style) {
        content.addView(PageUi.text(screen, text, style));
    }

    private void askUnit() {
        Rows.section(content, screen.getString(R.string.import_unit));
        addText(screen.getString(R.string.import_unit_text), R.style.Text_Secondary);
        SegmentedView unit = new SegmentedView(screen);
        unit.setOptions(Arrays.asList(screen.getString(R.string.unit_kg), screen.getString(R.string.unit_lb)));
        unit.select(pounds ? 1 : 0);
        unit.setListener(index -> {
            pounds = index == 1;
            show();
        });
        content.addView(unit, new LinearLayout.LayoutParams(-1, -2));
    }

    /** The best set of each session shows at a glance whether the unit and the dates are right. */
    private void showNewest() {
        int size = result.workouts.size();
        if (size == 0) {
            return;
        }
        Rows.section(content, screen.getString(R.string.import_latest));
        LinearLayout group = Rows.group(content);
        for (int i = size - 1; i >= Math.max(0, size - NEWEST); i--) {
            Workout workout = result.workouts.get(i);
            SetEntry best = workout.getSets().get(0);
            for (SetEntry set : workout.getSets()) {
                best = set.getWeight() > best.getWeight() ? set : best;
            }
            Rows.add(group, 0, Formats.sessionName(screen, workout),
                    name(best.getExerciseId()) + " " + ProgressText.setValue(screen, best),
                    ProgressText.dayWithYear(workout.getEpochDay()), null);
        }
    }

    private void showRecognized() {
        if (recognized.isEmpty()) {
            return;
        }
        if (showsRecognized) {
            List<String> inOrder = new ArrayList<>(names.keySet());
            inOrder.retainAll(recognized);
            showExercises(R.string.import_known, R.string.import_known_text, inOrder);
            return;
        }
        Rows.section(content, screen.getString(R.string.import_known));
        Rows.add(Rows.group(content), 0, screen.getString(R.string.import_known_text), null,
                String.valueOf(recognized.size()), () -> {
                    showsRecognized = true;
                    show();
                });
    }

    private void showExercises(int title, int text, List<String> list) {
        Rows.section(content, screen.getString(title));
        addText(screen.getString(text), R.style.Text_Secondary);
        LinearLayout group = Rows.group(content);
        for (String name : list) {
            String id = chosen.get(name);
            boolean left = id == null || id.equals(HistoryImport.LEAVE_OUT);
            Rows.add(group, 0, name, Formats.count(screen, R.plurals.planned_sets, names.get(name)),
                    left ? screen.getString(R.string.import_left_out) : name(id), () -> ask(name));
        }
    }

    private String name(String id) {
        for (Map.Entry<String, CustomExercise> entry : own.entrySet()) {
            if (entry.getValue().getId().equals(id)) {
                return entry.getKey();
            }
        }
        Exercise exercise = ExerciseCatalog.byId(id);
        return exercise == null ? id : ExerciseWords.name(screen, exercise);
    }

    private void ask(String name) {
        asked = name;
        String[] choices = {screen.getString(R.string.import_library), screen.getString(R.string.import_own),
                screen.getString(R.string.import_leave_out)};
        new MaterialAlertDialogBuilder(screen).setTitle(name).setItems(choices, (dialog, which) -> {
            if (which == 0) {
                host.openLibrary();
            } else if (which == 1) {
                askMuscle(name);
            } else {
                choose(name, HistoryImport.LEAVE_OUT);
            }
        }).setNegativeButton(R.string.cancel, null).show();
    }

    void chosenFromLibrary(String id) {
        if (asked != null && id != null) {
            choose(asked, id);
        }
    }

    private void askMuscle(String name) {
        String[] muscles = new String[MuscleGroup.values().length];
        for (int i = 0; i < muscles.length; i++) {
            muscles[i] = Labels.of(screen, MuscleGroup.values()[i]);
        }
        ChoiceSheet.show(screen, screen.getString(R.string.import_muscle), name, muscles, null, -1, 0, index -> {
            boolean weighted = file.hasWeight(name);
            CustomExercise exercise = new CustomExercise("own_" + UUID.randomUUID(), name,
                    MuscleGroup.values()[index].name(),
                    (weighted ? Equipment.MACHINES : Equipment.BODYWEIGHT).name(), weighted);
            own.put(name, exercise);
            choose(name, exercise.getId());
        });
    }

    private void choose(String name, String id) {
        chosen.put(name, id);
        show();
    }
}
