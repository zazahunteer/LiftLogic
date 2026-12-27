package com.liftlogic.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResult;
import androidx.recyclerview.widget.RecyclerView;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.Supersets;
import com.liftlogic.app.core.engine.WorkoutCompletion;
import com.liftlogic.app.core.model.BodyArea;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.core.readiness.ReadinessSnapshot;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.OpenSetStore;
import com.liftlogic.app.data.health.ReadinessLoader;
import com.liftlogic.app.ui.views.WorkoutBar;

import java.util.ArrayList;
import java.util.List;

/**
 * The workout in progress. One exercise is open with its sets as a table, and one tap on a tick
 * logs a set and starts the rest.
 * <p>
 * Every set is saved the moment it is logged. If the app is closed in the
 * middle, the workout is still there and can be continued.
 * <p>
 * This class has the life of the screen. The parts are SessionSetup (the targets), WorkoutList and
 * OpenExercise (the list), SetTable and SetSaver (the sets), ExerciseCards (the choices of an
 * exercise), RestPanel (the countdown) and FinishFlow (the end).
 */
public class WorkoutActivity extends BaseActivity {
    public static final String EXTRA_PLAN_INDEX = "plan_index";
    private static final String EXTRA_QUICK_EXERCISE = "quick_exercise";
    private static final String STATE_OPEN = "open_exercise";
    private static final String STATE_AFTER = "after";

    private final SessionSetup setup = new SessionSetup(this);
    private final FinishFlow finish = new FinishFlow(this);
    private final ExerciseCards cards = new ExerciseCards(this);
    private final SetVoice voice = new SetVoice(this);
    private final List<WorkoutRow> rows = new ArrayList<>();
    private Workout workout;
    private Gym gym;
    private SetSaver sets;
    private OpenSetStore openSets;
    private RestPanel rest;
    private WorkoutList adapter;
    private WorkoutScroll scroll;
    /** The exercise that opens when the reps left of the last set are answered, or null. */
    private String afterAnswer;
    private TextView sessionTime;
    /** The exercise order the list was last built from. */
    private List<String> orderShown = new ArrayList<>();
    /** The exercises of a workout that was made by this screen, or null when it was going on already. */
    private List<String> orderCreated;

    static boolean hasData(ActivityResult result) {
        return result.getResultCode() == RESULT_OK && result.getData() != null;
    }

    Workout workout() {
        return workout;
    }

    Gym gym() {
        return gym;
    }

    List<WorkoutRow> rows() {
        return rows;
    }

    RestPanel rest() {
        return rest;
    }

    SetSaver sets() {
        return sets;
    }

    OpenSetStore openSets() {
        return openSets;
    }

    FinishFlow finishFlow() {
        return finish;
    }

    /** The sets of the open exercise, or null. */
    SetTable table() {
        return adapter == null ? null : adapter.table();
    }

    /** Draws the list and the bar again after any change of the sets. */
    void setsChanged() {
        sets.findRecords();
        adapter.refresh();
        showBar();
    }

    private void showBar() {
        float[] shares = new float[rows.size()];
        for (int i = 0; i < shares.length; i++) {
            shares[i] = (float) workout.plannedSetsDone(rows.get(i).exercise.getId())
                    / Math.max(1, rows.get(i).target.getSets());
        }
        ((WorkoutBar) findViewById(R.id.workoutBar)).show(shares);
    }

    /** @return the card of this exercise, or null */
    WorkoutRow rowOf(String exerciseId) {
        for (WorkoutRow row : rows) {
            if (row.exercise.getId().equals(exerciseId)) {
                return row;
            }
        }
        return null;
    }

    /** Opens this exercise and brings it to the top. A second tap on the open one changes nothing. */
    void open(WorkoutRow row) {
        if (row == null) {
            return;
        }
        afterAnswer = null;
        adapter.open(row.exercise.getId());
        scroll.toTop(rows.indexOf(row));
    }

    /**
     * A set was logged: the rest starts, and the exercise of the next set opens by itself.
     * @param more true while the open exercise has rows left
     */
    void setLogged(WorkoutRow row, boolean more) {
        SetEntry latest = workout.getSets().get(workout.getSets().size() - 1);
        rest.start(row, latest);
        String id = row.exercise.getId();
        boolean turn = latest.fillsPlan() && Supersets.goesOn(workout, id);
        String next = turn || !more ? Supersets.after(workout, id) : id;
        setsChanged();
        sets.praise(latest);
        if (next == null) {
            scroll.toTop(rows.size());
        } else if (!next.equals(id) && table() != null && table().asksRepsLeft()) {
            afterAnswer = next;
        } else if (!next.equals(id)) {
            open(rowOf(next));
        } else {
            // The rest timer takes room at the bottom.
            scroll.keepVisible(() -> table() == null ? null : table().nextView());
        }
    }

    SetVoice voice() {
        return voice;
    }

    /** The reps left were answered, or the rest is over: the exercise that waited for it opens. */
    void goOn() {
        if (afterAnswer != null) {
            open(rowOf(afterAnswer));
        }
    }

    void saveOpenNumber() {
        adapter.commit(true);
    }

    void takeBack(SetEntry set) {
        if (table() != null) {
            table().takeBack(set);
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!requireData()) {
            return;
        }
        if (AppData.get().activeWorkout() == null && !getIntent().hasExtra(EXTRA_PLAN_INDEX)) {
            // Nothing to resume (for example a rest notification or Resume tapped just after
            // Finish). Only an explicit start may create a session, so a finished one is never
            // replaced by a new empty "in progress" workout.
            startActivity(new Intent(this, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
            finish();
            return;
        }
        setContentView(R.layout.activity_workout);
        padBottomWithKeyboard(R.id.workoutControls);
        setUpToolbar(R.string.title_workout, true);
        // The phone lies next to the bar: the next number has to be readable without a tap.
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        openWorkout();
        // The same name as on Today and in the Resume row.
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(Formats.sessionName(this, workout));
        }
        sets = new SetSaver(this);
        openSets = new OpenSetStore(this, workout.getId());
        rest = new RestPanel(this);
        sessionTime = findViewById(R.id.sessionTime);
        Spoken.describe(sessionTime, () -> getString(R.string.workout_time_spoken, Spoken.duration(
                WorkoutCompletion.activeMillis(workout, System.currentTimeMillis()) / 1000)));
        buildRows();
        showList(savedInstanceState);
        AppData.get().saveWorkout(workout);
        showSessionTime();
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                leave();
            }
        });
    }

    /** A workout that was opened and left as it was is not kept. Everything else waits on Today. */
    private void leave() {
        adapter.commit(false);
        if (orderCreated != null && workout.getSets().isEmpty() && !openSets.hasOwnNumbers(orderCreated)
                && workout.getExerciseOrder().equals(orderCreated)) {
            finish.leaveEmpty();
        } else {
            finish();
        }
    }

    private void openWorkout() {
        workout = AppData.get().activeWorkout();
        gym = SessionSetup.gymOf(workout);
        if (workout == null) {
            workout = setup.create(getIntent(), gym);
            orderCreated = new ArrayList<>(workout.getExerciseOrder());
        }
        if (workout.getGymSnapshot() == null) {
            workout.setGymSnapshot(SessionSetup.copyOf(gym));
        }
    }

    /** Opens the exercise that was open before, the one "Log set" on Today asked for, or the next one. */
    private void showList(Bundle saved) {
        String wanted = saved != null ? saved.getString(STATE_OPEN) : getIntent().getStringExtra(EXTRA_QUICK_EXERCISE);
        afterAnswer = saved == null ? null : saved.getString(STATE_AFTER);
        voice.restore(saved);
        WorkoutRow row = wanted == null ? null : rowOf(wanted);
        adapter = new WorkoutList(this, cards, row != null ? wanted : Supersets.current(workout));
        sets.findRecords();
        RecyclerView list = findViewById(R.id.exerciseList);
        scroll = new WorkoutScroll(list);
        list.setAdapter(adapter);
        showBar();
        scroll.startAt(rows.indexOf(rowOf(adapter.openId())));
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (adapter != null) {
            out.putString(STATE_OPEN, adapter.openId());
            out.putString(STATE_AFTER, afterAnswer);
            voice.save(out);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (rest != null) {
            rest.onStart();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (workout == null) {
            return;
        }
        if (workout.isFinished() && !finish.isCompleting()) {
            // Finished meanwhile (by a sync from another device): this screen must not stay editable.
            finish.showResult();
            return;
        }
        Workout fresh = freshCopy();
        if (fresh != null && !fresh.getExerciseOrder().equals(orderShown)) {
            takeFreshCopy();
            rebuild();
        }
        ExerciseNote.refresh(this);
        finish.askAboutForgotten();
    }

    @Override
    protected void onPause() {
        if (adapter != null && !workout.isFinished()) {
            adapter.commit(false);
        }
        super.onPause();
    }

    @Override
    protected void onStop() {
        if (rest != null) {
            rest.onStop();
        }
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        finish.close();
        super.onDestroy();
    }

    /** This workout as the app has it now, or null when it is not the active one any more. */
    private Workout freshCopy() {
        Workout fresh = AppData.get().activeWorkout();
        return fresh != null && fresh.getId().equals(workout.getId()) ? fresh : null;
    }

    /** Goes on with the workout as the app has it now, when another screen or a sync replaced it. */
    void takeFreshCopy() {
        Workout fresh = freshCopy();
        if (fresh != null) {
            workout = fresh;
        }
    }

    /** The training time in minutes: it stands still in a long pause and goes on with the next set. */
    void showSessionTime() {
        long minutes = WorkoutCompletion.activeMillis(workout, System.currentTimeMillis()) / 60_000;
        String time = getString(R.string.rd_minutes, (int) minutes);
        if (!time.contentEquals(sessionTime.getText())) {
            sessionTime.setText(time);
        }
    }

    @Override
    protected View snackbarAnchor() {
        // The timer remains usable while a message is visible.
        return findViewById(R.id.timerPanel);
    }

    private void buildRows() {
        List<BodyArea> painful = showPain();
        rows.clear();
        rows.addAll(setup.rows(workout, gym, painful));
        orderShown = new ArrayList<>(workout.getExerciseOrder());
        ShortSheet.bind(findViewById(R.id.shortNotice), workout);
        findViewById(R.id.emptyText).setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);
    }

    /**
     * Shows the line about today's check-in above the list.
     * @return the places that hurt, empty when nothing does
     */
    private List<BodyArea> showPain() {
        ReadinessSnapshot readiness = ReadinessLoader.compute(AppData.get(), System.currentTimeMillis());
        List<BodyArea> painful = new ArrayList<>(readiness.painAreas);
        TextView notice = findViewById(R.id.painNotice);
        notice.setVisibility(readiness.has(ReadinessSnapshot.Reason.PAIN) ? View.VISIBLE : View.GONE);
        notice.setText(painful.isEmpty() ? getString(R.string.pain_workout_no_place)
                : getString(R.string.pain_workout, PainText.areas(this, painful)));
        return painful;
    }

    /** Called after the list of exercises changed: new targets, new cards, save. */
    void rebuild() {
        buildRows();
        adapter.notifyDataSetChanged();
        setsChanged();
        AppData.get().saveWorkout(workout);
    }
}
