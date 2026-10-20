package com.liftlogic.app.ui;

import android.app.Activity;
import android.content.pm.PackageManager;
import android.health.connect.HealthConnectException;
import android.health.connect.HealthConnectManager;
import android.health.connect.InsertRecordsResponse;
import android.health.connect.TimeInstantRangeFilter;
import android.health.connect.datatypes.BodyFatRecord;
import android.health.connect.datatypes.Metadata;
import android.health.connect.datatypes.NutritionRecord;
import android.health.connect.datatypes.Record;
import android.health.connect.datatypes.SleepSessionRecord;
import android.health.connect.datatypes.WeightRecord;
import android.health.connect.datatypes.units.Energy;
import android.health.connect.datatypes.units.Mass;
import android.health.connect.datatypes.units.Percentage;
import android.os.Build;
import android.os.Bundle;
import android.os.OutcomeReceiver;
import android.widget.TextView;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

/**
 * DEBUG BUILD ONLY. Writes synthetic, clearly fake records into this phone's
 * Health Connect so the real read path (permissions, paging, change tokens,
 * edits, deletions) can be exercised on an emulator without a watch or scale.
 * The records' origin is LiftLogic itself, and every value is invented.
 *
 * adb shell am start -n com.liftlogic.app/.ui.HealthSeedActivity --es action seed|weight|edit|clear
 *
 * The write permissions are declared only in the debug manifest.
 */
@androidx.annotation.RequiresApi(34)
public class HealthSeedActivity extends Activity {

    private static final String[] WRITE = {
            "android.permission.health.WRITE_WEIGHT", "android.permission.health.WRITE_BODY_FAT",
            "android.permission.health.WRITE_SLEEP", "android.permission.health.WRITE_NUTRITION"};

    private TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        status = new TextView(this);
        status.setPadding(48, 160, 48, 48);
        status.setTextSize(18);
        setContentView(status);
        if (Build.VERSION.SDK_INT < 34) {
            status.setText("Needs Android 14+");
            return;
        }
        boolean all = true;
        for (String permission : WRITE) {
            all &= checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
        }
        if (!all) {
            requestPermissions(WRITE, 1);
            return;
        }
        run();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (Build.VERSION.SDK_INT >= 34) {
            run();
        }
    }

    private void run() {
        String action = getIntent().getStringExtra("action");
        HealthConnectManager manager = getSystemService(HealthConnectManager.class);
        if ("clear".equals(action)) {
            clear(manager);
        } else if ("weight".equals(action)) {
            double kg = getIntent().getFloatExtra("kg", 82.4f);
            List<Record> one = new ArrayList<>();
            one.add(weight("w-now-" + System.currentTimeMillis(), Instant.now(), kg));
            insert(manager, one, "Inserted one weigh-in of " + kg + " kg");
        } else if ("edit".equals(action)) {
            // The source corrects today's 82.4 kg to 82.1 kg: same client id, higher version.
            List<Record> fixed = new ArrayList<>();
            fixed.add(new WeightRecord.Builder(meta("w-today", 2), today(7, 5), Mass.fromGrams(82_100))
                    .setZoneOffset(offset()).build());
            insert(manager, fixed, "Edited today's weigh-in to 82.1 kg");
        } else {
            insert(manager, seed(), "Seeded synthetic weight, body fat, sleep and food");
        }
    }

    private List<Record> seed() {
        List<Record> records = new ArrayList<>();
        double[] kg = {80.0, 80.2, 80.4, 80.6, 80.8, 81.0};
        int[] ago = {12, 10, 8, 5, 3, 1};
        for (int i = 0; i < kg.length; i++) {
            records.add(weight("w-" + ago[i], day(ago[i], 7, 0), kg[i]));
        }
        records.add(weight("w-1-evening", day(1, 20, 0), 81.6)); // a second real reading that day
        records.add(weight("w-today", today(7, 5), 82.4));
        records.add(new BodyFatRecord.Builder(meta("bf-1", 1), day(1, 7, 1), Percentage.fromValue(18.5))
                .setZoneOffset(offset()).build());
        for (int ago2 = 14; ago2 >= 0; ago2--) {
            boolean shortNight = ago2 <= 2;
            Instant end = day(ago2, 7, 0);
            Instant start = end.minusSeconds(shortNight ? 5 * 3600 + 30 * 60 : 7 * 3600 + 45 * 60);
            List<SleepSessionRecord.Stage> stages = new ArrayList<>();
            stages.add(new SleepSessionRecord.Stage(start, end.minusSeconds(15 * 60),
                    SleepSessionRecord.StageType.STAGE_TYPE_SLEEPING_LIGHT));
            stages.add(new SleepSessionRecord.Stage(end.minusSeconds(15 * 60), end,
                    SleepSessionRecord.StageType.STAGE_TYPE_AWAKE_IN_BED));
            records.add(new SleepSessionRecord.Builder(meta("s-" + ago2, 1), start, end).setStages(stages)
                    .setStartZoneOffset(offset()).setEndZoneOffset(offset()).build());
        }
        records.add(new SleepSessionRecord.Builder(meta("nap-0", 1), today(14, 0), today(14, 40))
                .setStartZoneOffset(offset()).setEndZoneOffset(offset()).build());
        records.add(meal("f-0-b", today(8, 0), 500, null));
        records.add(meal("f-0-l", today(13, 0), 700, 40.0));
        for (int ago3 = 1; ago3 <= 3; ago3++) {
            records.add(meal("f-" + ago3 + "-b", day(ago3, 8, 0), 600, 35.0));
            records.add(meal("f-" + ago3 + "-d", day(ago3, 19, 0), 1500, 90.0));
        }
        return records;
    }

    private WeightRecord weight(String id, Instant at, double kg) {
        return new WeightRecord.Builder(meta(id, 1), at, Mass.fromGrams(kg * 1000)).setZoneOffset(offset()).build();
    }

    private NutritionRecord meal(String id, Instant start, double kcal, Double protein) {
        NutritionRecord.Builder builder = new NutritionRecord.Builder(meta(id, 1), start, start.plusSeconds(1200))
                .setEnergy(Energy.fromCalories(kcal * 1000)).setStartZoneOffset(offset()).setEndZoneOffset(offset());
        if (protein != null) {
            builder.setProtein(Mass.fromGrams(protein));
        }
        return builder.build();
    }

    private static Metadata meta(String clientId, long version) {
        // A client id makes a second seed update the same records instead of adding copies.
        return new Metadata.Builder().setClientRecordId("liftlogic-seed-" + clientId)
                .setClientRecordVersion(version).build();
    }

    private static Instant day(int daysAgo, int hour, int minute) {
        return LocalDate.now().minusDays(daysAgo).atTime(hour, minute).atZone(ZoneId.systemDefault()).toInstant();
    }

    private static Instant today(int hour, int minute) {
        return day(0, hour, minute);
    }

    private static ZoneOffset offset() {
        return ZoneId.systemDefault().getRules().getOffset(Instant.now());
    }

    private void insert(HealthConnectManager manager, List<Record> records, String done) {
        manager.insertRecords(records, getMainExecutor(),
                new OutcomeReceiver<InsertRecordsResponse, HealthConnectException>() {
                    @Override
                    public void onResult(InsertRecordsResponse response) {
                        status.setText(done + " (" + response.getRecords().size() + " records, synthetic)");
                    }

                    @Override
                    public void onError(HealthConnectException error) {
                        status.setText("Insert failed: " + error.getMessage());
                    }
                });
    }

    private void clear(HealthConnectManager manager) {
        TimeInstantRangeFilter all = new TimeInstantRangeFilter.Builder()
                .setStartTime(Instant.now().minusSeconds(400L * 86400)).setEndTime(Instant.now().plusSeconds(86400))
                .build();
        Class<?>[] types = {WeightRecord.class, BodyFatRecord.class, SleepSessionRecord.class, NutritionRecord.class};
        int[] left = {types.length};
        for (Class<?> type : types) {
            @SuppressWarnings("unchecked")
            Class<? extends Record> recordType = (Class<? extends Record>) type;
            manager.deleteRecords(recordType, all, getMainExecutor(), new OutcomeReceiver<Void, HealthConnectException>() {
                @Override
                public void onResult(Void result) {
                    if (--left[0] == 0) {
                        status.setText("Deleted all synthetic records written by LiftLogic");
                    }
                }

                @Override
                public void onError(HealthConnectException error) {
                    status.setText("Delete failed: " + error.getMessage());
                }
            });
        }
    }
}
