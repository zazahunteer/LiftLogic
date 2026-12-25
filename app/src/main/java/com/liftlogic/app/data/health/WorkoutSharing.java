package com.liftlogic.app.data.health;

import android.content.Context;
import android.health.connect.HealthConnectException;
import android.health.connect.HealthConnectManager;
import android.health.connect.InsertRecordsResponse;
import android.health.connect.RecordIdFilter;
import android.health.connect.datatypes.ExerciseSessionRecord;
import android.health.connect.datatypes.ExerciseSessionType;
import android.health.connect.datatypes.Metadata;
import android.health.connect.datatypes.Record;
import android.os.Build;
import android.os.OutcomeReceiver;

import androidx.annotation.RequiresApi;

import com.liftlogic.app.core.health.SharedWorkout;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.body.BodyRepository;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * "Share my workouts": finished workouts go to Health Connect, so other apps on this phone can see them.
 *
 * It is off until the user turns it on. It writes the time and the name of the workout day, nothing else.
 * It only follows the saved workouts: whatever goes wrong here, the workout itself is already safe, and the
 * next change or the next start of the app tries again. The rules are in {@link SharedWorkout}.
 */
public final class WorkoutSharing {
    private static final String KEY_SINCE = "setting:share_since";
    private static final String KEY_WRITTEN = "setting:share_written";
    private static final String OFF = "off";

    private static boolean running;
    private static boolean again;

    private WorkoutSharing() {
    }

    /** True when the user turned it on and Android allows it. */
    public static boolean isOn(Context context) {
        return since(BodyRepository.get(context)) != null && HealthAccess.granted(context, HealthAccess.WRITE_EXERCISE);
    }

    /** Workouts from now on are shared. Call it after the permission was given. */
    public static void turnOn(Context context) {
        BodyRepository repository = BodyRepository.get(context);
        if (repository != null) {
            repository.putSetting(KEY_SINCE, String.valueOf(System.currentTimeMillis()));
            follow(context);
        }
    }

    /** Nothing new is shared. What is already in Health Connect stays there until {@link #removeShared}. */
    public static void turnOff(Context context) {
        BodyRepository repository = BodyRepository.get(context);
        if (repository != null) {
            repository.putSetting(KEY_SINCE, OFF);
        }
    }

    /** How many workouts of this account are in Health Connect now. */
    public static int sharedCount(Context context) {
        BodyRepository repository = BodyRepository.get(context);
        return repository == null ? 0 : written(repository).size();
    }

    /** Takes every shared workout out of Health Connect. The workouts in LiftLogic stay. */
    public static void removeShared(Context context, Runnable done, Runnable failed) {
        BodyRepository repository = BodyRepository.get(context);
        if (repository == null || !HealthAccess.isSupported()
                || !HealthAccess.granted(context, HealthAccess.WRITE_EXERCISE)) {
            failed.run();
            return;
        }
        Map<String, String> written = written(repository);
        Api34.delete(context.getApplicationContext(), new ArrayList<>(written.keySet()), () -> {
            repository.putSetting(KEY_WRITTEN, null);
            done.run();
        }, failed);
    }

    /** Brings Health Connect up to the saved workouts. Cheap when nothing changed. */
    public static void follow(Context context) {
        BodyRepository repository = AppData.get().isLoaded() ? BodyRepository.get(context) : null;
        Long since = since(repository);
        if (since == null || !HealthAccess.isSupported()
                || !HealthAccess.granted(context, HealthAccess.WRITE_EXERCISE)) {
            return;
        }
        if (running) {
            again = true;
            return;
        }
        Map<String, String> written = written(repository);
        SharedWorkout.Changes changes = SharedWorkout.changes(AppData.get().getWorkouts(), written, since,
                !AppData.get().historyMayBeIncomplete());
        if (changes.isEmpty()) {
            return;
        }
        running = true;
        Context app = context.getApplicationContext();
        Api34.write(app, changes.write, () -> {
            for (Workout workout : changes.write) {
                written.put(workout.getId(), SharedWorkout.signature(workout));
            }
            remember(repository, written);
            Api34.delete(app, changes.delete, () -> {
                written.keySet().removeAll(changes.delete);
                remember(repository, written);
                finished(app);
            }, WorkoutSharing::stopped);
        }, WorkoutSharing::stopped);
    }

    private static void finished(Context app) {
        running = false;
        if (again) {
            again = false;
            follow(app);
        }
    }

    /** Not now. Nothing is remembered as written, so the next change tries it again. */
    private static void stopped() {
        running = false;
        again = false;
    }

    /** The moment it was turned on, or null while it is off or the settings are not read yet. */
    private static Long since(BodyRepository repository) {
        String value = repository == null || !repository.isLoaded() ? null : repository.setting(KEY_SINCE);
        try {
            return value == null || OFF.equals(value) ? null : Long.valueOf(value);
        } catch (NumberFormatException damaged) {
            return null;
        }
    }

    private static Map<String, String> written(BodyRepository repository) {
        return SharedWorkout.fromText(repository.setting(KEY_WRITTEN));
    }

    private static void remember(BodyRepository repository, Map<String, String> written) {
        if (repository.isCurrent()) {
            repository.putSetting(KEY_WRITTEN, SharedWorkout.toText(written));
        }
    }

    @RequiresApi(api = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private static final class Api34 {

        static void write(Context app, List<Workout> workouts, Runnable done, Runnable failed) {
            HealthConnectManager manager = app.getSystemService(HealthConnectManager.class);
            if (workouts.isEmpty() || manager == null) {
                (manager == null ? failed : done).run();
                return;
            }
            List<Record> records = new ArrayList<>();
            for (Workout workout : workouts) {
                records.add(record(workout));
            }
            try {
                manager.insertRecords(records, app.getMainExecutor(),
                        new OutcomeReceiver<InsertRecordsResponse, HealthConnectException>() {
                            @Override
                            public void onResult(InsertRecordsResponse response) {
                                done.run();
                            }

                            @Override
                            public void onError(HealthConnectException error) {
                                failed.run();
                            }
                        });
            } catch (RuntimeException error) {
                // The permission was taken back a moment ago.
                failed.run();
            }
        }

        static void delete(Context app, List<String> ids, Runnable done, Runnable failed) {
            HealthConnectManager manager = app.getSystemService(HealthConnectManager.class);
            if (ids.isEmpty() || manager == null) {
                (manager == null ? failed : done).run();
                return;
            }
            List<RecordIdFilter> filters = new ArrayList<>();
            for (String id : ids) {
                filters.add(RecordIdFilter.fromClientRecordId(ExerciseSessionRecord.class, id));
            }
            try {
                manager.deleteRecords(filters, app.getMainExecutor(),
                        new OutcomeReceiver<Void, HealthConnectException>() {
                            @Override
                            public void onResult(Void nothing) {
                                done.run();
                            }

                            @Override
                            public void onError(HealthConnectException error) {
                                failed.run();
                            }
                        });
            } catch (RuntimeException error) {
                failed.run();
            }
        }

        /** The id of the workout makes the record the same one every time, and the version lets the new one win. */
        private static ExerciseSessionRecord record(Workout workout) {
            Metadata metadata = new Metadata.Builder().setClientRecordId(workout.getId())
                    .setClientRecordVersion(System.currentTimeMillis())
                    .setRecordingMethod(Metadata.RECORDING_METHOD_ACTIVELY_RECORDED).build();
            Instant start = Instant.ofEpochMilli(workout.getDateMillis());
            Instant end = Instant.ofEpochMilli(SharedWorkout.end(workout));
            ZoneId zone = zone(workout);
            ExerciseSessionRecord.Builder record = new ExerciseSessionRecord.Builder(metadata, start, end,
                    ExerciseSessionType.EXERCISE_SESSION_TYPE_STRENGTH_TRAINING)
                    .setStartZoneOffset(zone.getRules().getOffset(start))
                    .setEndZoneOffset(zone.getRules().getOffset(end));
            String title = SharedWorkout.title(workout);
            if (!title.isEmpty()) {
                record.setTitle(title);
            }
            return record.build();
        }

        private static ZoneId zone(Workout workout) {
            try {
                return workout.getZoneId() == null ? ZoneId.systemDefault() : ZoneId.of(workout.getZoneId());
            } catch (DateTimeException damaged) {
                return ZoneId.systemDefault();
            }
        }
    }
}
