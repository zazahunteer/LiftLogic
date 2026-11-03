package com.liftlogic.app.ui;

import android.content.Context;
import android.content.Intent;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import com.liftlogic.app.R;
import com.liftlogic.app.core.health.ConnectionState;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.body.BodyRepository;
import com.liftlogic.app.data.health.HealthAccess;
import com.liftlogic.app.data.health.HealthReadResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Connections > Watch. Three steps: choose the app of the watch, turn on Health Connect in it, allow. Then the
 * page shows what really arrived. The pulse of a workout and the activities of other apps are asked one by one.
 */
public class WatchActivity extends SourceActivity {
    private static final String[] ALL = {HealthAccess.READ_SLEEP, HealthAccess.READ_RESTING_HR, HealthAccess.READ_HRV,
            HealthAccess.READ_HEART_RATE, HealthAccess.READ_EXERCISE};

    private final ActivityResultLauncher<String[]> permissions =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                if (result.containsValue(false) && !result.containsValue(true)) {
                    showMessage(R.string.conn_not_allowed);
                }
                read();
                redraw();
            });

    @Override
    int title() {
        return R.string.conn_watch;
    }

    static ConnectionState state(Context context) {
        return ConnectionState.of(HealthAccess.isSupported(), HealthAccess.count(context, ALL) > 0, newest());
    }

    /** The time of the newest value that arrived. */
    static long newest() {
        HealthReadResult result = AppData.get().health().getResult();
        return Math.max(AppData.get().health().getNewestActivityMillis(), result == null ? 0 : result.newestFromWatch());
    }

    @Override
    void draw(LinearLayout content) {
        ConnectionState state = state(this);
        addState(content, state, newest());
        if (state == ConnectionState.NEEDS_ANDROID_14) {
            return;
        }
        if (state == ConnectionState.NOT_CONNECTED) {
            addSteps(content);
            return;
        }
        addReadProblem(content);
        addArrived(content);
        if (state == ConnectionState.WAITING) {
            addSetUp(content);
        }
        addWorkouts(content);
        LinearLayout more = Rows.nextGroup(content);
        Rows.add(more, 0, getString(R.string.bx_sync_now), refreshed(), null, () -> {
            read();
            redraw();
        });
        if (state == ConnectionState.WORKING) {
            addAppRow(more);
        }
        addDisconnect(content, () -> HealthAccess.setOff(this, true, ALL));
    }

    private void addSteps(LinearLayout content) {
        addNote(content, getString(R.string.watch_gives));
        addSetUp(content);
        Rows.section(content, getString(R.string.watch_step_allow));
        addNote(content, getString(R.string.watch_step_allow_note));
        content.addView(PageUi.action(this, getString(R.string.conn_allow), true, () -> ask(HealthAccess.BODY_PERMISSIONS)));
    }

    /** Steps one and two: which app, and what to turn on in it. */
    private void addSetUp(LinearLayout content) {
        Rows.section(content, getString(R.string.watch_step_app));
        addAppRow(Rows.group(content));
        WatchApps app = WatchApps.chosen(this);
        if (app == null) {
            Rows.section(content, getString(R.string.watch_step_turn_on_any));
            addNote(content, getString(R.string.watch_other));
            return;
        }
        Rows.section(content, getString(R.string.watch_step_turn_on, app.title(this)));
        addNote(content, getString(app.steps));
        addNote(content, getString(R.string.watch_step_sync));
        Intent open = app.launch(this);
        if (open != null) {
            content.addView(PageUi.action(this, getString(R.string.watch_open_app, app.title(this)), false,
                    () -> startActivity(open)));
        }
    }

    private void addAppRow(ViewGroup group) {
        WatchApps chosen = WatchApps.chosen(this);
        Rows.add(group, 0, getString(R.string.watch_app), chosen == null ? null : chosen.title(this),
                chosen == null ? getString(R.string.watch_choose) : null, this::chooseApp);
    }

    private void chooseApp() {
        WatchApps[] apps = WatchApps.values();
        String[] names = new String[apps.length];
        for (int i = 0; i < apps.length; i++) {
            names[i] = apps[i].title(this);
        }
        WatchApps chosen = WatchApps.chosen(this);
        ChoiceSheet.show(this, getString(R.string.watch_app), null, names, null,
                chosen == null ? -1 : chosen.ordinal(), 0, choice -> {
                    apps[choice].choose(this);
                    redraw();
                });
    }

    /** Asks Android only when it is not allowed yet; after "Disconnect" a tap is enough. */
    private void ask(String... wanted) {
        HealthAccess.setOff(this, false, wanted);
        List<String> missing = new ArrayList<>();
        for (String permission : wanted) {
            if (!HealthAccess.allowedByAndroid(this, permission)) {
                missing.add(permission);
            }
        }
        if (missing.isEmpty()) {
            read();
            redraw();
        } else {
            permissions.launch(missing.toArray(new String[0]));
        }
    }

    private void addArrived(LinearLayout content) {
        HealthReadResult result = AppData.get().health().getResult();
        Rows.section(content, getString(R.string.watch_arrived));
        LinearLayout group = Rows.group(content);
        addKind(group, R.string.bx_kind_sleep, HealthAccess.READ_SLEEP, result == null ? null : result.sleepSource,
                result == null ? null : result.sleepDaysBySource);
        addKind(group, R.string.bx_kind_rhr, HealthAccess.READ_RESTING_HR, result == null ? null : result.pulseSource,
                result == null ? null : result.pulseDaysBySource);
        addKind(group, R.string.bx_kind_hrv, HealthAccess.READ_HRV, result == null ? null : result.hrvSource,
                result == null ? null : result.hrvDaysBySource);
        if (result != null && result.sleepDaysBySource.size() > 1) {
            addSleepSource(group, result);
        }
        addNote(content, getString(R.string.watch_missing_note));
    }

    /** A kind says where it came from, that nothing came, or offers its own permission. */
    private void addKind(LinearLayout group, int name, String permission, String source, Map<String, Integer> days) {
        if (!HealthAccess.granted(this, permission)) {
            Rows.add(group, 0, getString(name), null, getString(R.string.conn_allow), () -> ask(permission));
        } else if (source == null || days == null || days.get(source) == null) {
            Rows.add(group, 0, getString(name), null, getString(R.string.watch_nothing_yet), null);
        } else {
            Rows.add(group, 0, getString(name), NutritionText.source(this, source),
                    Formats.count(this, R.plurals.watch_days, days.get(source)), null);
        }
    }

    private void addSleepSource(LinearLayout group, HealthReadResult result) {
        BodyRepository repository = BodyRepository.get(this);
        if (repository == null) {
            return;
        }
        List<String> origins = new ArrayList<>(result.sleepDaysBySource.keySet());
        String chosen = repository.sleepSource();
        String[] names = new String[origins.size() + 1];
        names[0] = getString(R.string.bx_sleep_source_auto);
        for (int i = 0; i < origins.size(); i++) {
            names[i + 1] = NutritionText.source(this, origins.get(i)) + " · "
                    + Formats.count(this, R.plurals.bx_nights_from, result.sleepDaysBySource.get(origins.get(i)));
        }
        Rows.add(group, 0, getString(R.string.bx_sleep_source), null,
                chosen == null ? names[0] : NutritionText.source(this, chosen),
                () -> ChoiceSheet.show(this, getString(R.string.bx_sleep_source), null, names, null,
                        chosen == null ? 0 : origins.indexOf(chosen) + 1, 0, which -> {
                            repository.setSleepSource(which == 0 ? null : origins.get(which - 1));
                            read();
                        }));
    }

    private String refreshed() {
        HealthReadResult result = AppData.get().health().getResult();
        return getString(R.string.bx_last_refresh, result == null || result.cached ? getString(R.string.bx_never)
                : ConnectionWords.when(this, result.readAtMillis));
    }

    /** Two more kinds, each with its own switch and its own question of Android. */
    private void addWorkouts(LinearLayout content) {
        Rows.section(content, getString(R.string.watch_workouts));
        LinearLayout group = Rows.group(content);
        addSwitch(group, R.string.watch_pulse, R.string.watch_pulse_note, HealthAccess.READ_HEART_RATE);
        addSwitch(group, R.string.watch_activities, R.string.watch_activities_note, HealthAccess.READ_EXERCISE);
    }

    private void addSwitch(LinearLayout group, int title, int note, String permission) {
        SwitchRow.add(group, getString(title), getString(note), HealthAccess.granted(this, permission), on -> {
            if (on) {
                ask(permission);
            } else {
                HealthAccess.setOff(this, true, permission);
            }
        });
    }
}
