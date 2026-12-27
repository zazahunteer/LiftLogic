package com.liftlogic.app.ui;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.liftlogic.app.R;
import com.liftlogic.app.background.RestTimerService;
import com.liftlogic.app.core.engine.RestClock;
import com.liftlogic.app.core.engine.Supersets;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.data.RestStore;

import java.util.List;

/** The rest countdown above the bottom bar, and the connection to the service that keeps counting. */
final class RestPanel implements RestTimerService.Listener {
    /** A light set needs no long rest. */
    private static final int WARM_UP_REST_SECONDS = 60;
    private static final int STEP_SECONDS = 15;
    private static final int TICK_MILLIS = 500;
    /** With larger text the buttons would cut the time. They stay in the rest editor. */
    private static final float MAX_SCALE_WITH_BUTTONS = 1.3f;

    private final WorkoutActivity screen;
    private final View panel;
    private final TextView time;
    private final TextView next;
    private final ProgressBar progress;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            screen.showSessionTime();
            showCountdown();
            handler.postDelayed(this, TICK_MILLIS);
        }
    };
    private RestTimerService service;
    private boolean bound;
    private final ServiceConnection connection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            service = ((RestTimerService.LocalBinder) binder).getService();
            service.setListener(RestPanel.this);
            if (service.isRunning()) {
                onTimerTick(service.getSecondsLeft(), service.getTotalSeconds());
            } else {
                onTimerFinished();
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            service = null;
        }
    };

    RestPanel(WorkoutActivity screen) {
        this.screen = screen;
        panel = screen.findViewById(R.id.timerPanel);
        time = screen.findViewById(R.id.timerText);
        next = screen.findViewById(R.id.timerNext);
        progress = screen.findViewById(R.id.timerProgress);
        panel.setOnClickListener(v -> RestEditor.show(screen, screen.workout()));
        Spoken.describe(panel, this::spoken);
        Spoken.clickLabel(panel, R.string.rest_actions_spoken);
        View less = screen.findViewById(R.id.timerLess);
        View add = screen.findViewById(R.id.timerAdd);
        View skip = screen.findViewById(R.id.timerSkip);
        if (screen.getResources().getConfiguration().fontScale > MAX_SCALE_WITH_BUTTONS) {
            less.setVisibility(View.GONE);
            add.setVisibility(View.GONE);
            skip.setVisibility(View.GONE);
        }
        less.setOnClickListener(v -> new RestStore(screen).adjust(-STEP_SECONDS));
        add.setOnClickListener(v -> new RestStore(screen).adjust(STEP_SECONDS));
        skip.setOnClickListener(v -> {
            new RestStore(screen).clear();
            if (service != null) {
                service.skip();
            }
        });
    }

    /** The time left and what comes next, for TalkBack. */
    private CharSequence spoken() {
        RestStore store = new RestStore(screen);
        RestClock clock = store.read();
        String words = screen.getString(R.string.rest_spoken,
                Spoken.duration((store.left(clock) + 999) / 1000), next.getText());
        return clock != null && clock.paused
                ? words + ". " + screen.getString(R.string.ux_rest_paused_status) : words;
    }

    void onStart() {
        handler.post(tick);
        bound = screen.bindService(new Intent(screen, RestTimerService.class), connection, Context.BIND_AUTO_CREATE);
    }

    void onStop() {
        handler.removeCallbacksAndMessages(null);
        if (bound) {
            if (service != null) {
                service.setListener(null);
            }
            screen.unbindService(connection);
            bound = false;
            service = null;
        }
    }

    private void showCountdown() {
        RestStore store = new RestStore(screen);
        RestClock state = store.read();
        long left = store.left(state);
        if (left > 0 && state.sessionId.equals(screen.workout().getId())) {
            // Also right after the screen was opened again, when no set was logged on it yet.
            showNext(state.exerciseId);
            onTimerTick((int) Math.ceil(left / 1000.0), (int) (state.total / 1000));
        } else {
            onTimerFinished();
        }
    }

    private void showNext(String restingAfter) {
        for (WorkoutRow row : screen.rows()) {
            if (row.exercise.getId().equals(restingAfter)) {
                String text = nextText(nextRow(row));
                if (!text.contentEquals(next.getText())) {
                    next.setText(text);
                }
                return;
            }
        }
    }

    private String nextText(WorkoutRow following) {
        return following == null ? screen.getString(R.string.next_none)
                : screen.getString(R.string.next_exercise, ExerciseWords.name(screen, following.exercise));
    }

    @Override
    public void onTimerTick(int secondsLeft, int totalSeconds) {
        panel.setVisibility(View.VISIBLE);
        RestClock clock = new RestStore(screen).read();
        String label = Formats.clock(secondsLeft);
        screen.findViewById(R.id.timerState)
                .setVisibility(clock != null && clock.paused ? View.VISIBLE : View.GONE);
        if (!time.getText().toString().equals(label)) {
            time.setText(label);
        }
        progress.setMax(totalSeconds);
        progress.setProgress(secondsLeft);
    }

    @Override
    public void onTimerFinished() {
        if (panel.getVisibility() == View.VISIBLE) {
            panel.setVisibility(View.GONE);
            screen.goOn();
        }
    }

    /**
     * Starts the rest after a set.
     * @return true when a countdown is running now
     */
    boolean start(WorkoutRow current, SetEntry logged) {
        Workout workout = screen.workout();
        WorkoutRow following = nextRow(current);
        String text = nextText(following);
        next.setText(text);
        RestStore store = new RestStore(screen);
        try {
            String id = current.exercise.getId();
            int own = workout.getRestOverrides().getOrDefault(id, current.target.getRestSeconds());
            int seconds = logged.countsAsWork() ? Supersets.restAfter(workout, id, own)
                    : Math.min(own, WARM_UP_REST_SECONDS);
            store.start(workout.getId(), logged.getId(), current.exercise.getId(), seconds);
            if (seconds > 0) {
                RestTimerService.start(screen, seconds, text, following == null ? text : speech(following));
                screen.notifications.askForRestTimer();
            }
        } catch (IllegalStateException notAllowed) {
            // Android did not allow the service to start now. The workout goes on without the timer.
        }
        boolean resting = store.left(store.read()) > 0;
        if (resting) {
            panel.setVisibility(View.VISIBLE);
        }
        return resting;
    }

    /** What the voice says at the end of the rest: the exercise, the weight and the reps. */
    private String speech(WorkoutRow row) {
        List<SetEntry> done = screen.workout().setsOf(row.exercise.getId());
        double weight = done.isEmpty() ? row.target.getWeight() : done.get(done.size() - 1).getWeight();
        String name = ExerciseWords.name(screen, row.exercise);
        String reps = Formats.count(screen, R.plurals.rd_reps, row.target.getReps());
        if (weight <= 0) {
            return screen.getString(R.string.speech_next_reps, name, reps);
        }
        return screen.getString(WeightUnits.pounds() ? R.string.speech_next_pounds : R.string.speech_next_weight,
                name, Formats.weight(WeightUnits.display(weight)), reps);
    }

    /** The exercise of the next set: its superset first, then the same one until its sets are done. */
    private WorkoutRow nextRow(WorkoutRow current) {
        return screen.rowOf(Supersets.after(screen.workout(), current.exercise.getId()));
    }

    /** Ends the countdown and its notification, also when the service is not bound right now. */
    void stop() {
        if (service != null) {
            service.skip();
        } else {
            screen.stopService(new Intent(screen, RestTimerService.class));
        }
    }
}
