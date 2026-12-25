package com.liftlogic.app.ui;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.health.connect.HealthConnectManager;
import android.widget.LinearLayout;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.liftlogic.app.R;
import com.liftlogic.app.core.health.ConnectionState;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.body.BodyRepository;
import com.liftlogic.app.data.health.HealthAccess;
import com.liftlogic.app.data.health.ReadinessLoader;
import com.liftlogic.app.data.health.WorkoutSharing;

/**
 * Account > Connections: the Google account, the watch and the scale, the food app and the calendar, each with one
 * state. Signing in is not a consent to read anything: every source is allowed on its own page and after a tap.
 */
public class ConnectionsActivity extends SourceActivity {
    /** The first page of Health Connect. The SDK has no name for it. */
    private static final String HEALTH_CONNECT_HOME = "android.health.connect.action.HEALTH_HOME_SETTINGS";

    private final ActivityResultLauncher<String> sharing =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), allowed -> {
                if (allowed) {
                    WorkoutSharing.turnOn(this);
                } else {
                    showMessage(R.string.share_not_allowed);
                }
                redraw();
            });
    private boolean moreOpen;

    @Override
    int title() {
        return R.string.bx_connections;
    }

    @Override
    void draw(LinearLayout content) {
        addNote(content, getString(R.string.conn_intro));

        Rows.section(content, getString(R.string.connections_google));
        boolean google = AppData.get().auth().isLinked("google.com");
        Rows.add(Rows.group(content), 0, google ? AppData.get().auth().email() : getString(R.string.conn_google_row), null,
                getString(google ? R.string.conn_on : R.string.conn_off),
                () -> startActivity(new Intent(this, SignInMethodsActivity.class)));

        Rows.section(content, getString(R.string.conn_watch_and_scale));
        LinearLayout devices = Rows.group(content);
        addSource(devices, R.string.conn_watch, "watch", WatchActivity.state(this), WatchActivity.newest());
        addSource(devices, R.string.conn_scale, "scale", ScaleActivity.state(this), ScaleActivity.newest(this));
        addSharing(devices);

        Rows.section(content, getString(R.string.conn_food_app));
        addSource(Rows.group(content), R.string.conn_food, "food", FoodSourceActivity.state(this),
                FoodSourceActivity.newest());

        Rows.section(content, getString(R.string.conn_calendar));
        Rows.add(Rows.group(content), R.drawable.ic_calendar, getString(R.string.calendar_add),
                getString(R.string.calendar_note), null, () -> CalendarEvent.open(this));

        Rows.add(Rows.nextGroup(content), 0, getString(R.string.other_services),
                getString(R.string.other_services_row), null, () -> OtherServices.show(this));
        if (moreOpen) {
            addMore(content);
        } else {
            PageUi.more(content, () -> {
                moreOpen = true;
                redraw();
            });
        }
    }

    private void addSource(LinearLayout group, int name, String source, ConnectionState state, long newest) {
        Rows.add(group, 0, getString(name), ConnectionWords.state(this, state, newest), null,
                () -> startActivity(SourceActivity.of(this, source)));
    }

    private void addSharing(LinearLayout group) {
        if (!HealthAccess.isSupported()) {
            Rows.add(group, 0, getString(R.string.share_title), getString(R.string.conn_needs_android), null, null);
            return;
        }
        boolean on = WorkoutSharing.isOn(this);
        SwitchRow.add(group, getString(R.string.share_title), getString(R.string.share_note), on, this::share);
        int shared = WorkoutSharing.sharedCount(this);
        if (!on && shared > 0 && HealthAccess.granted(this, HealthAccess.WRITE_EXERCISE)) {
            Rows.add(group, 0, getString(R.string.share_remove), getString(R.string.share_remove_note),
                    String.valueOf(shared), this::removeShared);
        }
    }

    private void share(boolean on) {
        if (!on) {
            WorkoutSharing.turnOff(this);
            redraw();
        } else if (HealthAccess.granted(this, HealthAccess.WRITE_EXERCISE)) {
            WorkoutSharing.turnOn(this);
        } else {
            sharing.launch(HealthAccess.WRITE_EXERCISE);
        }
    }

    private void removeShared() {
        WorkoutSharing.removeShared(this, () -> {
            Feedback.show(this, Feedback.Kind.SAVED, R.string.share_removed);
            redraw();
        }, () -> Feedback.show(this, Feedback.Kind.ERROR, R.string.share_remove_failed));
    }

    private void addMore(LinearLayout content) {
        Rows.section(content, getString(R.string.bx_privacy));
        addNote(content, getString(R.string.bx_privacy_note));
        LinearLayout group = Rows.group(content);
        if (HealthAccess.isSupported()) {
            Rows.add(group, 0, getString(R.string.bx_manage_access), null, null, this::openAndroidSettings);
        }
        Rows.add(group, 0, getString(R.string.bx_remove_imported), null, null, this::askToRemoveImported);
    }

    /** The page of this app. Some phones keep it for the system only: then the first page of Health Connect opens. */
    private void openAndroidSettings() {
        Intent ofThisApp = new Intent(HealthConnectManager.ACTION_MANAGE_HEALTH_PERMISSIONS)
                .putExtra(Intent.EXTRA_PACKAGE_NAME, getPackageName());
        if (!opens(ofThisApp) && !opens(new Intent(HEALTH_CONNECT_HOME))) {
            showMessage(R.string.bx_status_unavailable);
        }
    }

    private boolean opens(Intent intent) {
        try {
            startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException refused) {
            return false;
        }
    }

    private void askToRemoveImported() {
        new MaterialAlertDialogBuilder(this).setTitle(R.string.bx_remove_imported_title)
                .setMessage(R.string.bx_remove_imported_text)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.bx_remove_imported, (dialog, which) -> removeImported()).show();
    }

    private void removeImported() {
        BodyRepository repository = BodyRepository.get(this);
        if (repository == null) {
            return;
        }
        repository.removeImported(() -> {
            // The copies in memory go too; the scores are computed again.
            AppData data = AppData.get();
            data.health().setDays(null);
            data.health().getNutrition().clear();
            data.health().setResult(null);
            ReadinessLoader.compute(data, System.currentTimeMillis());
            Feedback.show(this, Feedback.Kind.SAVED, R.string.bx_removed);
            redraw();
        });
    }
}
