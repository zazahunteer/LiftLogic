package com.liftlogic.app.data.body;

import android.content.Context;
import android.health.connect.HealthConnectException;
import android.health.connect.HealthConnectManager;
import android.health.connect.ReadRecordsRequestUsingFilters;
import android.health.connect.ReadRecordsResponse;
import android.health.connect.TimeInstantRangeFilter;
import android.health.connect.changelog.ChangeLogTokenRequest;
import android.health.connect.changelog.ChangeLogTokenResponse;
import android.health.connect.changelog.ChangeLogsRequest;
import android.health.connect.changelog.ChangeLogsResponse;
import android.health.connect.datatypes.BodyFatRecord;
import android.health.connect.datatypes.InstantRecord;
import android.health.connect.datatypes.LeanBodyMassRecord;
import android.health.connect.datatypes.Record;
import android.health.connect.datatypes.WeightRecord;
import android.os.Build;
import android.os.OutcomeReceiver;

import androidx.annotation.RequiresApi;

import com.liftlogic.app.core.body.BodyMetric;
import com.liftlogic.app.core.body.Measurement;
import com.liftlogic.app.data.health.HealthAccess;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executor;

/**
 * Reads scale readings from Health Connect into the account's database:
 * weight, and when the user also allowed it, body fat and lean body mass as
 * device estimates. Read only; nothing is ever written to Health Connect.
 *
 * <ol>
 * <li>First run: a changes token is taken BEFORE the records of the readable
 *     window are paged, so a reading written during the paging is replayed
 *     later instead of lost. The rows and the token are saved together.</li>
 * <li>Later runs: the changes since the token, page by page. Each page and the
 *     token after it are saved in one transaction; a failure keeps the old
 *     token, so the page is simply read again. Edits replace the row with
 *     the same record id; deletions remove it.</li>
 * <li>An expired token: the readable window is read again in full and
 *     reconciled. Nothing is removed unless every page was read.</li>
 * </ol>
 * A failed or partial read never removes data. The same record read twice
 * stays one row, because the row id is the app plus the record id.
 */
@RequiresApi(api = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
public final class ScaleImporter {
    /** What one sync run found. */
    public enum Outcome { UPDATED, NOTHING_NEW, NO_PERMISSION, NOT_ENABLED, UNAVAILABLE, ERROR, ACCOUNT_CHANGED }

    public interface Callback {
        /** On the main thread. */
        void onDone(Outcome outcome, int records);
    }

    /** Health Connect lets an app read about 30 days before its first permission without the history permission. */
    static final int READABLE_DAYS = 30;
    private static final int PAGE_SIZE = 500;

    private final Context context;
    private final HealthConnectManager manager;
    private final Executor mainExecutor;
    private final BodyRepository repository;
    private final Callback callback;
    private final List<Class<? extends Record>> types = new ArrayList<>();
    private final Set<BodyMetric> metrics = EnumSet.noneOf(BodyMetric.class);
    private final String stream;
    private int records;

    private ScaleImporter(Context context, BodyRepository repository, Callback callback) {
        this.context = context.getApplicationContext();
        this.manager = this.context.getSystemService(HealthConnectManager.class);
        this.mainExecutor = this.context.getMainExecutor();
        this.repository = repository;
        this.callback = callback;
        types.add(WeightRecord.class);
        metrics.add(BodyMetric.WEIGHT);
        StringBuilder name = new StringBuilder("scale:W");
        if (repository.compositionImportEnabled()) {
            if (HealthAccess.granted(this.context, HealthAccess.READ_BODY_FAT)) {
                types.add(BodyFatRecord.class);
                metrics.add(BodyMetric.BODY_FAT);
                name.append('F');
            }
            if (HealthAccess.granted(this.context, HealthAccess.READ_LEAN_BODY_MASS)) {
                types.add(LeanBodyMassRecord.class);
                metrics.add(BodyMetric.LEAN_MASS);
                name.append('L');
            }
        }
        // A new set of types is a new stream with its own token.
        this.stream = name.toString();
    }

    /** Starts one foreground sync. Safe to call on every screen open: a running sync is not doubled. */
    public static void sync(Context context, BodyRepository repository, Callback callback) {
        if (!HealthAccess.isSupported()) {
            callback.onDone(Outcome.UNAVAILABLE, 0);
            return;
        }
        if (!repository.scaleImportEnabled()) {
            callback.onDone(Outcome.NOT_ENABLED, 0);
            return;
        }
        if (!HealthAccess.granted(context, HealthAccess.READ_WEIGHT)) {
            callback.onDone(Outcome.NO_PERMISSION, 0);
            return;
        }
        if (!SyncGate.begin(repository.uid() + "|scale")) {
            return; // the run in progress will tell the screens
        }
        new ScaleImporter(context, repository, (outcome, count) -> {
            SyncGate.end(repository.uid() + "|scale");
            callback.onDone(outcome, count);
        }).start();
    }

    private void start() {
        if (manager == null) {
            finish(Outcome.UNAVAILABLE, null);
            return;
        }
        repository.run(() -> {
            BodyStore.SyncState state = repository.store().state(stream);
            state.lastAttemptMillis = System.currentTimeMillis();
            repository.post(() -> {
                if (state.token == null) {
                    bootstrap(state);
                } else {
                    changes(state, state.token);
                }
            });
        });
    }

    private void bootstrap(BodyStore.SyncState state) {
        ChangeLogTokenRequest.Builder request = new ChangeLogTokenRequest.Builder();
        for (Class<? extends Record> type : types) {
            request.addRecordType(type);
        }
        try {
            manager.getChangeLogToken(request.build(), mainExecutor,
                    new OutcomeReceiver<ChangeLogTokenResponse, HealthConnectException>() {
                        @Override
                        public void onResult(ChangeLogTokenResponse response) {
                            Instant from = Instant.now().minus(Duration.ofDays(READABLE_DAYS));
                            readWindow(0, from, new ArrayList<Measurement>(), state, response.getToken());
                        }

                        @Override
                        public void onError(HealthConnectException error) {
                            fail(state, error);
                        }
                    });
        } catch (RuntimeException error) {
            fail(state, error);
        }
    }

    /** Reads every page of every type, then reconciles the window in one transaction. */
    private void readWindow(int typeIndex, Instant from, List<Measurement> fresh, BodyStore.SyncState state,
                            String token) {
        if (typeIndex >= types.size()) {
            if (!repository.isCurrent()) {
                finish(Outcome.ACCOUNT_CHANGED, null);
                return;
            }
            state.token = token;
            state.lastSuccessMillis = System.currentTimeMillis();
            state.lastError = null;
            state.lastCount = fresh.size();
            for (Measurement m : fresh) {
                state.lastObservationMillis = Math.max(state.lastObservationMillis, m.takenAtMillis);
            }
            records = fresh.size();
            repository.run(() -> {
                try {
                    repository.store().reconcileWindow(fresh, metrics, from.toEpochMilli(), state);
                } catch (RuntimeException failure) {
                    repository.post(() -> finish(Outcome.ERROR, failure));
                    return;
                }
                repository.post(() -> finish(fresh.isEmpty() ? Outcome.NOTHING_NEW : Outcome.UPDATED, null));
            });
            return;
        }
        readPages(types.get(typeIndex), from, -1, fresh,
                () -> readWindow(typeIndex + 1, from, fresh, state, token), state);
    }

    private <T extends Record> void readPages(Class<T> type, Instant from, long pageToken, List<Measurement> into,
                                              Runnable done, BodyStore.SyncState state) {
        ReadRecordsRequestUsingFilters.Builder<T> request = new ReadRecordsRequestUsingFilters.Builder<>(type)
                .setTimeRangeFilter(new TimeInstantRangeFilter.Builder().setStartTime(from)
                        .setEndTime(Instant.now().plus(Duration.ofHours(1))).build())
                .setPageSize(PAGE_SIZE);
        if (pageToken != -1) {
            request.setPageToken(pageToken);
        }
        try {
            manager.readRecords(request.build(), mainExecutor,
                    new OutcomeReceiver<ReadRecordsResponse<T>, HealthConnectException>() {
                        @Override
                        public void onResult(ReadRecordsResponse<T> response) {
                            for (T record : response.getRecords()) {
                                Measurement m = toMeasurement(record);
                                if (m != null) {
                                    into.add(m);
                                }
                            }
                            if (response.getNextPageToken() != -1) {
                                readPages(type, from, response.getNextPageToken(), into, done, state);
                            } else {
                                done.run();
                            }
                        }

                        @Override
                        public void onError(HealthConnectException error) {
                            fail(state, error);
                        }
                    });
        } catch (RuntimeException error) {
            fail(state, error); // for example a permission revoked during the run
        }
    }

    private void changes(BodyStore.SyncState state, String token) {
        try {
            manager.getChangeLogs(new ChangeLogsRequest.Builder(token).setPageSize(PAGE_SIZE).build(), mainExecutor,
                    new OutcomeReceiver<ChangeLogsResponse, HealthConnectException>() {
                        @Override
                        public void onResult(ChangeLogsResponse response) {
                            applyPage(state, response);
                        }

                        @Override
                        public void onError(HealthConnectException error) {
                            if (error.getErrorCode() == HealthConnectException.ERROR_INVALID_ARGUMENT) {
                                // The token expired (about 30 days without a sync): read the window again.
                                bootstrap(state);
                            } else {
                                fail(state, error);
                            }
                        }
                    });
        } catch (RuntimeException error) {
            fail(state, error);
        }
    }

    private void applyPage(BodyStore.SyncState state, ChangeLogsResponse response) {
        if (!repository.isCurrent()) {
            finish(Outcome.ACCOUNT_CHANGED, null);
            return;
        }
        List<Measurement> upserts = new ArrayList<>();
        for (Record record : response.getUpsertedRecords()) {
            Measurement m = toMeasurement(record);
            if (m != null) {
                upserts.add(m);
                state.lastObservationMillis = Math.max(state.lastObservationMillis, m.takenAtMillis);
            }
        }
        List<String> deleted = new ArrayList<>();
        for (ChangeLogsResponse.DeletedLog log : response.getDeletedLogs()) {
            deleted.add(log.getDeletedRecordId());
        }
        records += upserts.size() + deleted.size();
        state.token = response.getNextChangesToken();
        boolean more = response.hasMorePages();
        if (!more) {
            state.lastSuccessMillis = System.currentTimeMillis();
            state.lastError = null;
            state.lastCount = records;
        }
        repository.run(() -> {
            try {
                repository.store().applyImport(upserts, deleted, state);
            } catch (RuntimeException failure) {
                repository.post(() -> finish(Outcome.ERROR, failure));
                return;
            }
            repository.post(() -> {
                if (more) {
                    changes(state, state.token);
                } else {
                    finish(records == 0 ? Outcome.NOTHING_NEW : Outcome.UPDATED, null);
                }
            });
        });
    }

    private Measurement toMeasurement(Record record) {
        if (!(record instanceof InstantRecord)) {
            return null;
        }
        InstantRecord instant = (InstantRecord) record;
        BodyMetric metric;
        double value;
        if (record instanceof WeightRecord) {
            metric = BodyMetric.WEIGHT;
            value = ((WeightRecord) record).getWeight().getInGrams() / 1000.0;
        } else if (record instanceof BodyFatRecord) {
            metric = BodyMetric.BODY_FAT;
            value = ((BodyFatRecord) record).getPercentage().getValue();
        } else if (record instanceof LeanBodyMassRecord) {
            metric = BodyMetric.LEAN_MASS;
            value = ((LeanBodyMassRecord) record).getMass().getInGrams() / 1000.0;
        } else {
            return null;
        }
        if (!metrics.contains(metric)) {
            return null;
        }
        String origin = record.getMetadata().getDataOrigin().getPackageName();
        // The offset of the reading keeps the local day of a weigh-in made abroad.
        ZoneId zone = instant.getZoneOffset() != null ? instant.getZoneOffset() : ZoneId.systemDefault();
        Measurement m = Measurement.imported(origin == null ? "unknown" : origin, record.getMetadata().getId(),
                metric, Math.round(value * 1000) / 1000.0, instant.getTime().toEpochMilli(), zone,
                record.getMetadata().getLastModifiedTime().toEpochMilli());
        return m;
    }

    private void fail(BodyStore.SyncState state, Exception error) {
        boolean permission = error instanceof SecurityException
                || (error instanceof HealthConnectException
                && ((HealthConnectException) error).getErrorCode() == HealthConnectException.ERROR_SECURITY);
        state.lastError = permission ? "permission" : "temporary";
        // Only the attempt is saved; rows and the old token stay as they were.
        repository.run(() -> {
            BodyStore.SyncState saved = repository.store().state(stream);
            saved.lastAttemptMillis = state.lastAttemptMillis;
            saved.lastError = state.lastError;
            repository.store().saveState(saved);
        });
        finish(permission ? Outcome.NO_PERMISSION : Outcome.ERROR, null);
    }

    private void finish(Outcome outcome, Exception ignored) {
        if (outcome == Outcome.UPDATED) {
            repository.reloadAfterImport();
        }
        callback.onDone(outcome, records);
    }
}
