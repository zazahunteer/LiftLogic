package com.liftlogic.app.ui;

import android.content.Context;
import android.widget.LinearLayout;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import com.liftlogic.app.R;
import com.liftlogic.app.core.body.Measurement;
import com.liftlogic.app.core.health.ConnectionState;
import com.liftlogic.app.data.DataCallback;
import com.liftlogic.app.data.body.BodyRepository;
import com.liftlogic.app.data.body.BodyStore;
import com.liftlogic.app.data.body.ScaleImporter;
import com.liftlogic.app.data.health.HealthAccess;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Connections > Scale: weigh-ins of a scale app; body fat and lean mass are asked separately. */
public class ScaleActivity extends SourceActivity {
    private final ActivityResultLauncher<String[]> weight =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                if (HealthAccess.granted(this, HealthAccess.READ_WEIGHT)) {
                    turnOn();
                } else {
                    showMessage(R.string.conn_not_allowed);
                }
            });
    private final ActivityResultLauncher<String[]> composition =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                BodyRepository repository = BodyRepository.get(this);
                if (repository != null && HealthAccess.count(this, HealthAccess.COMPOSITION_PERMISSIONS) > 0) {
                    repository.setCompositionImportEnabled(true);
                    sync();
                }
            });
    private BodyStore.SyncState lastSync;
    private boolean syncing;

    @Override
    int title() {
        return R.string.conn_scale;
    }

    static ConnectionState state(Context context) {
        BodyRepository repository = BodyRepository.get(context);
        boolean connected = repository != null && repository.scaleImportEnabled()
                && HealthAccess.granted(context, HealthAccess.READ_WEIGHT);
        return ConnectionState.of(HealthAccess.isSupported(), connected, newest(context));
    }

    /** The time of the newest imported weigh-in. */
    static long newest(Context context) {
        long newest = 0;
        BodyRepository repository = BodyRepository.get(context);
        if (repository != null) {
            for (Measurement reading : repository.all()) {
                if (reading.isImported()) {
                    newest = Math.max(newest, reading.takenAtMillis);
                }
            }
        }
        return newest;
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadLastSync();
    }

    @Override
    void draw(LinearLayout content) {
        BodyRepository repository = BodyRepository.get(this);
        ConnectionState state = state(this);
        addState(content, state, newest(this));
        if (repository == null || state == ConnectionState.NEEDS_ANDROID_14) {
            return;
        }
        if (state == ConnectionState.NOT_CONNECTED) {
            addNote(content, getString(R.string.bx_conn_scale_gives));
            addNote(content, getString(R.string.bx_scale_howto));
            content.addView(PageUi.action(this, getString(R.string.conn_allow), true, this::connect));
            addImported(content, repository);
            return;
        }
        if (syncing || repository.scaleSyncRunning()) {
            addNote(content, getString(R.string.bx_status_reading));
        } else if (lastSync != null && lastSync.lastError != null) {
            addNote(content, lastSync.lastSuccessMillis > 0
                    ? getString(R.string.bx_status_error, Formats.dateTime(lastSync.lastSuccessMillis))
                    : getString(R.string.bx_status_error_none));
        }
        if (state == ConnectionState.WAITING) {
            addNote(content, getString(R.string.bx_scale_howto));
        }
        addImported(content, repository);
        LinearLayout more = Rows.nextGroup(content);
        Rows.add(more, 0, getString(R.string.bx_sync_now), getString(R.string.bx_last_refresh,
                lastSync == null || lastSync.lastSuccessMillis == 0 ? getString(R.string.bx_never)
                        : ConnectionWords.when(this, lastSync.lastSuccessMillis)), null, this::sync);
        if (!repository.compositionImportEnabled()) {
            Rows.add(more, 0, getString(R.string.bx_also_composition), getString(R.string.scale_composition_note), null,
                    () -> composition.launch(HealthAccess.COMPOSITION_PERMISSIONS));
        }
        addDisconnect(content, () -> repository.setScaleImportEnabled(false));
    }

    /** Which apps the readings came from, and which one counts when a day has several. */
    private void addImported(LinearLayout content, BodyRepository repository) {
        Map<String, Integer> byApp = new LinkedHashMap<>();
        for (Measurement reading : repository.all()) {
            if (reading.isImported()) {
                byApp.merge(reading.originPackage, 1, Integer::sum);
            }
        }
        if (byApp.isEmpty()) {
            return;
        }
        Rows.section(content, getString(R.string.watch_arrived));
        LinearLayout group = Rows.group(content);
        for (Map.Entry<String, Integer> app : byApp.entrySet()) {
            Rows.add(group, 0, NutritionText.source(this, app.getKey()), null,
                    Formats.count(this, R.plurals.scale_readings, app.getValue()), null);
        }
        List<String> keys = new ArrayList<>();
        keys.add(null);
        keys.add("manual");
        keys.addAll(byApp.keySet());
        String[] names = new String[keys.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = InsightViews.source(this, keys.get(i));
        }
        String chosen = repository.preferredSource();
        Rows.add(group, 0, getString(R.string.bx_preferred_source), null, InsightViews.source(this, chosen),
                () -> ChoiceSheet.show(this, getString(R.string.bx_preferred_source), null, names, null,
                        Math.max(0, keys.indexOf(chosen)), 0, which -> {
                            repository.setPreferredSource(keys.get(which));
                            redraw();
                        }));
    }

    private void connect() {
        if (HealthAccess.granted(this, HealthAccess.READ_WEIGHT)) {
            turnOn();
        } else {
            weight.launch(HealthAccess.SCALE_PERMISSIONS);
        }
    }

    private void turnOn() {
        BodyRepository repository = BodyRepository.get(this);
        if (repository != null) {
            repository.setScaleImportEnabled(true);
            sync();
        }
    }

    private void sync() {
        BodyRepository repository = BodyRepository.get(this);
        if (repository == null || !HealthAccess.isSupported()) {
            return;
        }
        syncing = true;
        redraw();
        ScaleImporter.sync(this, repository, (outcome, count) -> {
            syncing = false;
            if (outcome == ScaleImporter.Outcome.NO_PERMISSION) {
                showMessage(R.string.conn_not_allowed);
            }
            loadLastSync();
        });
    }

    private void loadLastSync() {
        BodyRepository repository = BodyRepository.get(this);
        if (repository == null) {
            return;
        }
        repository.scaleState(new DataCallback<BodyStore.SyncState>() {
            @Override
            public void onSuccess(BodyStore.SyncState state) {
                lastSync = state;
                if (!isFinishing()) {
                    redraw();
                }
            }

            @Override
            public void onError(Exception error) {
                // The page keeps what it knows.
            }
        });
    }
}
