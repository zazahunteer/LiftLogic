package com.liftlogic.app.data.health;

import android.content.Context;
import android.health.connect.HealthConnectManager;
import android.health.connect.TimeInstantRangeFilter;
import android.health.connect.datatypes.ExerciseSessionRecord;
import android.health.connect.datatypes.ExerciseSessionType;
import android.health.connect.datatypes.HeartRateRecord;
import android.os.Build;

import androidx.annotation.RequiresApi;

import com.liftlogic.app.core.health.OtherActivity;
import com.liftlogic.app.core.health.OtherActivity.Kind;
import com.liftlogic.app.core.health.WorkoutPulse;
import com.liftlogic.app.data.AppData;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Reads the pulse of a workout and the activities of other apps from Health Connect, each only with its own
 * permission. Nothing is stored and nothing goes to the account or to an AI: the screens ask again when they open.
 * An error or a missing permission is an answer without data, so a workout never waits for a watch.
 */
public final class WatchReader {
    /** Health Connect gives an app the last 30 days before its first permission, not more. */
    private static final int DAYS_BACK = 30;
    private static final long DAY_MILLIS = 86_400_000L;

    private WatchReader() {
    }

    /** @param done gets the pulse, or null when no watch measured it */
    public static void pulse(Context context, long startMillis, long endMillis, Consumer<WorkoutPulse> done) {
        if (HealthAccess.isSupported() && HealthAccess.granted(context, HealthAccess.READ_HEART_RATE)
                && endMillis > startMillis) {
            Api34.pulse(context.getApplicationContext(), startMillis, endMillis, done);
        } else {
            done.accept(null);
        }
    }

    /** Everything other apps stored as an exercise in this time, also what LiftLogic wrote there itself. */
    public static void activities(Context context, long startMillis, long endMillis,
                                  Consumer<List<OtherActivity>> done) {
        if (HealthAccess.isSupported() && HealthAccess.granted(context, HealthAccess.READ_EXERCISE)
                && endMillis > startMillis) {
            Api34.activities(context.getApplicationContext(), startMillis, endMillis, done);
        } else {
            done.accept(new ArrayList<>());
        }
    }

    /** Remembers when another app last stored an activity, for the state of the connection. */
    public static void findNewestActivity(Context context, Runnable done) {
        long now = System.currentTimeMillis();
        activities(context, now - DAYS_BACK * DAY_MILLIS, now, found -> {
            long newest = 0;
            for (OtherActivity activity : found) {
                if (!activity.origin.equals(context.getPackageName())) {
                    newest = Math.max(newest, activity.endMillis);
                }
            }
            AppData.get().health().setNewestActivityMillis(newest);
            done.run();
        });
    }

    @RequiresApi(api = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private static final class Api34 {

        static void pulse(Context context, long start, long end, Consumer<WorkoutPulse> done) {
            HealthRecords records = records(context, error -> done.accept(null));
            if (records == null) {
                done.accept(null);
                return;
            }
            // Health Connect finds a record by its start, and a watch may keep one record open for hours.
            records.read(HeartRateRecord.class, between(start - DAY_MILLIS, end), found -> {
                List<WorkoutPulse.Sample> samples = new ArrayList<>();
                for (HeartRateRecord record : found) {
                    String origin = record.getMetadata().getDataOrigin().getPackageName();
                    for (HeartRateRecord.HeartRateSample sample : record.getSamples()) {
                        long time = sample.getTime().toEpochMilli();
                        if (time >= start && time <= end) {
                            samples.add(new WorkoutPulse.Sample(origin, time, sample.getBeatsPerMinute()));
                        }
                    }
                }
                done.accept(WorkoutPulse.of(samples, start, end));
            });
        }

        static void activities(Context context, long start, long end, Consumer<List<OtherActivity>> done) {
            HealthRecords records = records(context, error -> done.accept(new ArrayList<>()));
            if (records == null) {
                done.accept(new ArrayList<>());
                return;
            }
            records.read(ExerciseSessionRecord.class, between(start, end), found -> {
                List<OtherActivity> activities = new ArrayList<>();
                for (ExerciseSessionRecord record : found) {
                    activities.add(new OtherActivity(record.getMetadata().getId(),
                            record.getMetadata().getDataOrigin().getPackageName(), kind(record.getExerciseType()),
                            record.getTitle() == null ? null : record.getTitle().toString(),
                            record.getStartTime().toEpochMilli(), record.getEndTime().toEpochMilli()));
                }
                done.accept(activities);
            });
        }

        private static HealthRecords records(Context context, Consumer<Exception> onError) {
            HealthConnectManager manager = context.getSystemService(HealthConnectManager.class);
            return manager == null ? null : new HealthRecords(manager, context.getMainExecutor(), onError);
        }

        private static TimeInstantRangeFilter between(long start, long end) {
            return new TimeInstantRangeFilter.Builder().setStartTime(Instant.ofEpochMilli(start))
                    .setEndTime(Instant.ofEpochMilli(end)).build();
        }

        private static Kind kind(int type) {
            switch (type) {
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_RUNNING:
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_RUNNING_TREADMILL:
                    return Kind.RUN;
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_WALKING:
                    return Kind.WALK;
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_HIKING:
                    return Kind.HIKE;
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_BIKING:
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_BIKING_STATIONARY:
                    return Kind.RIDE;
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_SWIMMING_POOL:
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_SWIMMING_OPEN_WATER:
                    return Kind.SWIM;
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_ROWING:
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_ROWING_MACHINE:
                    return Kind.ROW;
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_ELLIPTICAL:
                    return Kind.ELLIPTICAL;
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_STAIR_CLIMBING:
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_STAIR_CLIMBING_MACHINE:
                    return Kind.STAIRS;
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_STRENGTH_TRAINING:
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_WEIGHTLIFTING:
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_CALISTHENICS:
                    return Kind.STRENGTH;
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING:
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_BOOT_CAMP:
                    return Kind.INTERVALS;
                default:
                    return calm(type);
            }
        }

        private static Kind calm(int type) {
            switch (type) {
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_YOGA:
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_STRETCHING:
                    return Kind.YOGA;
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_PILATES:
                    return Kind.PILATES;
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_DANCING:
                    return Kind.DANCE;
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_FOOTBALL_AMERICAN:
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_FOOTBALL_AUSTRALIAN:
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_SOCCER:
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_BASKETBALL:
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_VOLLEYBALL:
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_HANDBALL:
                    return Kind.BALL_GAME;
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_TENNIS:
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_BADMINTON:
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_SQUASH:
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_TABLE_TENNIS:
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_RACQUETBALL:
                    return Kind.RACKET_GAME;
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_MARTIAL_ARTS:
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_BOXING:
                    return Kind.MARTIAL_ARTS;
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_SKIING:
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_SNOWBOARDING:
                case ExerciseSessionType.EXERCISE_SESSION_TYPE_SKATING:
                    return Kind.WINTER_SPORT;
                default:
                    return Kind.OTHER;
            }
        }
    }
}
