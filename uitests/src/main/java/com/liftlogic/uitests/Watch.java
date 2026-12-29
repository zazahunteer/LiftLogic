package com.liftlogic.uitests;

import android.content.Context;
import android.health.connect.HealthConnectException;
import android.health.connect.HealthConnectManager;
import android.health.connect.InsertRecordsResponse;
import android.health.connect.ReadRecordsRequestUsingFilters;
import android.health.connect.ReadRecordsResponse;
import android.health.connect.TimeInstantRangeFilter;
import android.health.connect.datatypes.ExerciseSessionRecord;
import android.health.connect.datatypes.ExerciseSessionType;
import android.health.connect.datatypes.HeartRateRecord;
import android.health.connect.datatypes.HeartRateVariabilityRmssdRecord;
import android.health.connect.datatypes.Metadata;
import android.health.connect.datatypes.Record;
import android.health.connect.datatypes.RestingHeartRateRecord;
import android.health.connect.datatypes.SleepSessionRecord;
import android.os.OutcomeReceiver;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Plays the app of a watch: LiftLogic skips its own records, so another app has to write them. Every value is
 * invented. "seed" writes, "clear" takes all of it away, "list" tells which exercises are in Health Connect.
 *
 * adb shell am instrument -w -e watch seed com.liftlogic.uitests/.Runner
 */
final class Watch {
    private static final int NIGHTS = 14;
    private static final int PULSE_DAYS = 9;
    private static final int PULSE_STEP_MINUTES = 2;
    private static final long PATIENCE_SECONDS = 40;

    private final HealthConnectManager manager;

    Watch(Context context) {
        manager = context.getSystemService(HealthConnectManager.class);
    }

    String run(String action) {
        try {
            switch (action) {
                case "seed":
                    return seed();
                case "clear":
                    return clear();
                default:
                    return list();
            }
        } catch (Exception error) {
            return "failed: " + error;
        }
    }

    private String seed() throws Exception {
        List<Record> records = new ArrayList<>();
        for (int ago = 0; ago < NIGHTS; ago++) {
            Instant woke = at(ago, 6, 30);
            records.add(new SleepSessionRecord.Builder(meta("sleep-" + ago), woke.minusSeconds(27_000 - ago % 3 * 1200L),
                    woke).build());
            records.add(new RestingHeartRateRecord.Builder(meta("rest-" + ago), woke, 56 + ago % 4).build());
            records.add(new HeartRateVariabilityRmssdRecord.Builder(meta("hrv-" + ago), woke, 48 + ago % 5 * 3).build());
        }
        for (int ago = 0; ago < PULSE_DAYS; ago++) {
            addPulse(records, ago);
        }
        records.add(new ExerciseSessionRecord.Builder(meta("run"), at(1, 6, 40), at(1, 7, 15),
                ExerciseSessionType.EXERCISE_SESSION_TYPE_RUNNING).build());
        records.add(new ExerciseSessionRecord.Builder(meta("swim"), at(3, 21, 0), at(3, 21, 45),
                ExerciseSessionType.EXERCISE_SESSION_TYPE_SWIMMING_POOL).setTitle("Evening swim").build());
        CompletableFuture<InsertRecordsResponse> answer = new CompletableFuture<>();
        manager.insertRecords(records, Runnable::run, into(answer));
        return "wrote " + answer.get(PATIENCE_SECONDS, TimeUnit.SECONDS).getRecords().size() + " records";
    }

    /** One record of the whole day until now, with a value every two minutes. */
    private static void addPulse(List<Record> records, int ago) {
        Instant start = at(ago, 0, 5);
        Instant end = at(ago, 23, 55);
        if (end.isAfter(Instant.now())) {
            end = Instant.now().minusSeconds(30);
        }
        List<HeartRateRecord.HeartRateSample> samples = new ArrayList<>();
        int beat = 0;
        for (Instant time = start; time.isBefore(end); time = time.plusSeconds(PULSE_STEP_MINUTES * 60L)) {
            samples.add(new HeartRateRecord.HeartRateSample(105 + beat++ % 8 * 5, time));
        }
        if (!samples.isEmpty()) {
            records.add(new HeartRateRecord.Builder(meta("pulse-" + ago), start, end, samples).build());
        }
    }

    private String clear() throws Exception {
        List<Class<? extends Record>> types = List.of(SleepSessionRecord.class, RestingHeartRateRecord.class,
                HeartRateVariabilityRmssdRecord.class, HeartRateRecord.class, ExerciseSessionRecord.class);
        for (Class<? extends Record> type : types) {
            CompletableFuture<Void> answer = new CompletableFuture<>();
            manager.deleteRecords(type, always(), Runnable::run, into(answer));
            answer.get(PATIENCE_SECONDS, TimeUnit.SECONDS);
        }
        return "cleared";
    }

    private String list() throws Exception {
        CompletableFuture<ReadRecordsResponse<ExerciseSessionRecord>> answer = new CompletableFuture<>();
        manager.readRecords(new ReadRecordsRequestUsingFilters.Builder<>(ExerciseSessionRecord.class)
                .setTimeRangeFilter(always()).build(), Runnable::run, into(answer));
        StringBuilder text = new StringBuilder();
        for (ExerciseSessionRecord record : answer.get(PATIENCE_SECONDS, TimeUnit.SECONDS).getRecords()) {
            text.append(record.getMetadata().getDataOrigin().getPackageName()).append(" | ").append(record.getTitle())
                    .append(" | ").append(record.getStartTime()).append(" - ").append(record.getEndTime())
                    .append(" | ").append(record.getMetadata().getClientRecordId()).append('\n');
        }
        return text.length() == 0 ? "no exercises" : text.toString();
    }

    private static TimeInstantRangeFilter always() {
        return new TimeInstantRangeFilter.Builder().setStartTime(Instant.now().minusSeconds(400L * 86_400))
                .setEndTime(Instant.now().plusSeconds(86_400)).build();
    }

    private static <T> OutcomeReceiver<T, HealthConnectException> into(CompletableFuture<T> answer) {
        return new OutcomeReceiver<T, HealthConnectException>() {
            @Override
            public void onResult(T result) {
                answer.complete(result);
            }

            @Override
            public void onError(HealthConnectException error) {
                answer.completeExceptionally(error);
            }
        };
    }

    private static Metadata meta(String id) {
        return new Metadata.Builder().setClientRecordId("fake-watch-" + id)
                .setClientRecordVersion(System.currentTimeMillis()).build();
    }

    private static Instant at(int daysAgo, int hour, int minute) {
        return LocalDate.now().minusDays(daysAgo).atTime(hour, minute).atZone(ZoneId.systemDefault()).toInstant();
    }
}
