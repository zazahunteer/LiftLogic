package com.liftlogic.app.core.imports;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.export.SetsTable;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** The CSV files that the apps really write (checked on public samples, December 2026), and broken ones. */
public class HistoryImportTest {
    private static final ZoneId HOME = ZoneId.of("Asia/Jerusalem");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 26);

    private static final String STRONG = "Date,Workout Name,Duration,Exercise Name,Set Order,Weight,Reps,Distance,Seconds,"
            + "Notes,Workout Notes,RPE\n";
    private static final String HEVY = "\"title\",\"start_time\",\"end_time\",\"description\",\"exercise_title\","
            + "\"superset_id\",\"exercise_notes\",\"set_index\",\"set_type\",\"weight_kg\",\"reps\",\"distance_km\","
            + "\"duration_seconds\",\"rpe\"\n";
    private static final String FITNOTES =
            "Date,Exercise,Category,Weight (kg),Weight (lbs),Reps,Distance,Distance Unit,Time,Notes,Kind\n";

    private static HistoryFile read(String text) throws HistoryFile.Unreadable {
        return HistoryFile.read(text, TODAY);
    }

    private static HistoryImport.Result build(HistoryFile file, List<Workout> existing) {
        return HistoryImport.build(file, HistoryImport.recognise(file), false, existing, HOME);
    }

    private static HistoryImport.Result build(String text) throws HistoryFile.Unreadable {
        return build(read(text), Collections.emptyList());
    }

    @Test
    public void strongWithWarmUpDropAndRestTimer() throws Exception {
        HistoryFile file = read(STRONG
                + "2020-12-30 18:51:52,\"Evening Workout\",1h 30m,\"Bench Press (Barbell)\",W,40.0,8,0,0,\"\",\"\",\n"
                + "2020-12-30 18:51:52,\"Evening Workout\",1h 30m,\"Bench Press (Barbell)\",1,80.0,5,0,0,\"easy, really\",,8.5\n"
                + "2020-12-30 18:51:52,\"Evening Workout\",1h 30m,\"Bench Press (Barbell)\",Rest Timer,0,0,0,120,,,\n"
                + "2020-12-30 18:51:52,\"Evening Workout\",1h 30m,\"Bench Press (Barbell)\",D,60.0,9,0,0,,,\n"
                + "2020-12-30 18:51:52,\"Evening Workout\",1h 30m,\"Running\",1,0,0,5000,1500,,,\n");
        assertEquals(HistoryFile.App.STRONG, file.app);
        assertFalse("Strong never says kg or lb", file.unitKnown());
        assertEquals("the timer and the run", 2, file.leftOut);
        Workout workout = build(file, Collections.emptyList()).workouts.get(0);
        assertEquals(LocalDateTime.of(2020, 12, 30, 18, 51, 52).atZone(HOME).toInstant().toEpochMilli(),
                workout.getDateMillis());
        assertEquals(LocalDate.of(2020, 12, 30).toEpochDay(), workout.getEpochDay());
        assertEquals("Evening Workout", workout.getPlanTitle());
        assertEquals(5400, workout.getDurationSeconds());
        assertTrue(workout.isFinished());
        assertEquals(workout.getDateMillis() + 5_400_000L, workout.getFinishedAtMillis());
        assertEquals(3, workout.getSets().size());
        assertEquals(SetEntry.TYPE_WARMUP, workout.getSets().get(0).getType());
        assertEquals(SetEntry.TYPE_DROP, workout.getSets().get(2).getType());
        SetEntry work = workout.getSets().get(1);
        assertEquals("bench_press", work.getExerciseId());
        assertEquals(80, work.getWeight(), 0);
        assertEquals("easy, really", work.getNote());
        assertTrue(work.effortKnown());
        assertEquals("RPE 8.5 is at least one rep left", 1, work.getRir());
        assertFalse("no RPE is not zero reps left", workout.getSets().get(2).effortKnown());
    }

    @Test
    public void poundsBecomeKilograms() throws Exception {
        HistoryFile file = read(STRONG + "2024-11-02,Legs,15:30,Squat (Barbell),1,225,5,,0,,,\n");
        HistoryImport.Result result = HistoryImport.build(file, HistoryImport.recognise(file), true,
                Collections.emptyList(), HOME);
        Workout workout = result.workouts.get(0);
        assertEquals(102.058, workout.getSets().get(0).getWeight(), 0.001);
        assertEquals("15:30 is fifteen and a half minutes", 930, workout.getDurationSeconds());
        assertEquals("only the day is known: noon",
                LocalDateTime.of(2024, 11, 2, 12, 0).atZone(HOME).toInstant().toEpochMilli(), workout.getDateMillis());
    }

    @Test
    public void olderStrongWithSemicolonsAndUnits() throws Exception {
        HistoryFile file = read("Workout #;Date;Workout Name;Duration (sec);Exercise Name;Set Order;Weight (kg);Reps;RPE;Notes\n"
                + "1;2023-05-01 07:10:00;Morning;3600;Squat (Barbell);1;82,5;5;;\n");
        assertTrue(file.unitKnown());
        Workout workout = build(file, Collections.emptyList()).workouts.get(0);
        assertEquals("a decimal comma", 82.5, workout.getSets().get(0).getWeight(), 0);
        assertEquals(3600, workout.getDurationSeconds());
    }

    @Test
    public void hevyWithTypesAndEndTime() throws Exception {
        String session = "\"Pull, heavy\",\"3 Mar 2026, 13:54\",\"3 Mar 2026, 14:42\",\"Two\nlines\",";
        HistoryFile file = read("\uFEFF" + HEVY
                + session + "\"Lat Pulldown (Cable)\",,\"\",0,\"warmup\",27.5,12,,,\n"
                + session + "\"Lat Pulldown (Cable)\",,\"\",1,\"failure\",60,8,,,10\n"
                + session + "\"Lat Pulldown (Cable)\",,\"\",2,\"dropset\",40,10,,,\n"
                + session + "\"Plank\",,\"\",0,\"normal\",,,,60,\n");
        assertEquals(HistoryFile.App.HEVY, file.app);
        assertTrue(file.unitKnown());
        assertEquals(1, file.leftOut);
        Workout workout = build(file, Collections.emptyList()).workouts.get(0);
        assertEquals("Pull, heavy", workout.getPlanTitle());
        assertEquals(48 * 60, workout.getDurationSeconds());
        assertEquals("lat_pulldown", workout.getSets().get(0).getExerciseId());
        assertEquals(SetEntry.TYPE_FAILURE, workout.getSets().get(1).getType());
        assertEquals(0, workout.getSets().get(1).getRir());
        assertTrue(workout.getSets().get(1).effortKnown());
        assertEquals(SetEntry.TYPE_DROP, workout.getSets().get(2).getType());
    }

    @Test
    public void fitNotesWithBothUnitsInOneFile() throws Exception {
        HistoryFile file = read(FITNOTES
                + "2024-11-02,Squat (Barbell),Legs,100,,5,,,,,wr\n"
                + "2024-11-02,Squat (Barbell),Legs,,225,5,,,,,wr\n"
                + "2024-11-04,Chin Up,Back,,,8,,,,,r\n"
                + "2024-11-04,Plank,Core,,,,,,01:30,,t\n");
        assertEquals(HistoryFile.App.FITNOTES, file.app);
        assertTrue("sets without a weight need no unit", file.unitKnown());
        HistoryImport.Result result = build(file, Collections.emptyList());
        assertEquals(2, result.workouts.size());
        assertEquals(100, result.workouts.get(0).getSets().get(0).getWeight(), 0);
        assertEquals(102.058, result.workouts.get(0).getSets().get(1).getWeight(), 0.001);
        assertEquals("chin_up", result.workouts.get(1).getSets().get(0).getExerciseId());
        assertNull(result.workouts.get(1).getPlanTitle());
    }

    @Test
    public void theOwnTableComesBackAsItWas() throws Exception {
        Workout workout = new Workout();
        workout.setDateMillis(LocalDateTime.of(2026, 12, 3, 18, 5, 42).atZone(HOME).toInstant().toEpochMilli());
        workout.setEpochDay(LocalDate.of(2026, 12, 3).toEpochDay());
        workout.setZoneId(HOME.getId());
        workout.setPlanTitle("=Push, \"A\"");
        SetEntry warmUp = new SetEntry("bench_press", 40, 8, 0, 1);
        warmUp.setType(SetEntry.TYPE_WARMUP);
        warmUp.setEffortRecorded(false);
        SetEntry work = new SetEntry("bench_press", 82.5, 5, 2, 2);
        work.setNote("left\nshoulder");
        work.setEffortRecorded(true);
        workout.getSets().add(warmUp);
        workout.getSets().add(work);
        String table = SetsTable.write(Collections.singletonList(workout),
                id -> ExerciseCatalog.byId(id).getName(), HOME);
        HistoryFile file = read(table);
        assertEquals(HistoryFile.App.LIFTLOGIC, file.app);
        Workout back = build(file, Collections.emptyList()).workouts.get(0);
        assertEquals("=Push, \"A\"", back.getPlanTitle());
        assertEquals(2, back.getSets().size());
        assertEquals(SetEntry.TYPE_WARMUP, back.getSets().get(0).getType());
        assertFalse(back.getSets().get(0).effortKnown());
        assertEquals(82.5, back.getSets().get(1).getWeight(), 0);
        assertEquals(2, back.getSets().get(1).getRir());
        assertEquals("left\nshoulder", back.getSets().get(1).getNote());
        HistoryImport.Result again = build(file, Collections.singletonList(workout));
        assertEquals("the account has it already", 1, again.alreadyHere);
        assertTrue(again.workouts.isEmpty());
    }

    @Test
    public void theSameFileTwiceAddsNothing() throws Exception {
        String text = FITNOTES + "2024-11-02,Squat (Barbell),Legs,100,,5,,,,,wr\n"
                + "2024-11-03,Squat (Barbell),Legs,100,,5,,,,,wr\n";
        List<Workout> first = new ArrayList<>(build(text).workouts);
        assertEquals(2, first.size());
        HistoryImport.Result second = build(read(text), first);
        assertEquals(0, second.workouts.size());
        assertEquals(2, second.alreadyHere);
        assertEquals("a day with other sets is another workout", 1, build(read(FITNOTES
                + "2024-11-02,Squat (Barbell),Legs,100,,6,,,,,wr\n"), first).workouts.size());
    }

    @Test
    public void anUnknownExerciseWaitsForTheUser() throws Exception {
        HistoryFile file = read(FITNOTES + "2024-11-02,Yoke Walk Thing,Legs,100,,5,,,,,wr\n"
                + "2024-11-02,Squat (Barbell),Legs,100,,5,,,,,wr\n2024-11-02,Yoke Walk Thing,Legs,100,,5,,,,,wr\n");
        assertEquals("[Yoke Walk Thing, Squat (Barbell)]", HistoryImport.exercises(file).keySet().toString());
        Map<String, String> known = HistoryImport.recognise(file);
        assertNull(known.get("Yoke Walk Thing"));
        assertEquals(2, build(file, Collections.emptyList()).setsLeftOut);
        known.put("Yoke Walk Thing", "leg_press");
        HistoryImport.Result all = HistoryImport.build(file, known, false, Collections.emptyList(), HOME);
        assertEquals(3, all.sets);
        assertEquals("[leg_press, squat]", all.workouts.get(0).getExerciseOrder().toString());
        known.put("Yoke Walk Thing", HistoryImport.LEAVE_OUT);
        assertEquals(1, HistoryImport.build(file, known, false, Collections.emptyList(), HOME).sets);
    }

    @Test
    public void namesOfOtherAppsFindTheRightExercise() {
        ExerciseNames names = new ExerciseNames();
        String[][] pairs = {{"Bench Press (Barbell)", "bench_press"}, {"Bench Press (Dumbbell)", "db_bench_press"},
                {"Incline Bench Press (Barbell)", "incline_bench_press"}, {"Squat (Barbell)", "squat"},
                {"Incline Bench Press (Dumbbell)", "incline_db_press"}, {"Leg Press (Machine)", "leg_press"},
                {"Deadlift (Barbell)", "deadlift"}, {"Romanian Deadlift (Barbell)", "romanian_deadlift"},
                {"Overhead Press (Barbell)", "overhead_press"}, {"Shoulder Press (Dumbbell)", "db_shoulder_press"},
                {"Lateral Raise (Dumbbell)", "lateral_raise"}, {"Lateral Raise (Cable)", "cable_lateral_raise"},
                {"Bicep Curl (Dumbbell)", "db_curl"}, {"Bicep Curl (Barbell)", "barbell_curl"},
                {"Hammer Curls", "hammer_curl"}, {"Pull Up", "pull_up"}, {"Pullups", "pull_up"}, {"Chin Up", "chin_up"},
                {"Bent Over Row (Barbell)", "barbell_row"}, {"Dumbbell Row", "db_row"}, {"Face Pull", "face_pull"},
                {"Lying Leg Curl (Machine)", "leg_curl"}, {"Leg Extension (Machine)", "leg_extension"},
                {"Hip Thrust (Barbell)", "hip_thrust"}, {"Bulgarian Split Squat", "split_squat"},
                {"Seated Row (Cable)", "seated_cable_row"}, {"Triceps Pushdown", "triceps_pushdown"},
                {"Crunches", "crunch"}, {"Skullcrusher (Barbell)", "skull_crusher"}, {"Dips", "dip"}};
        List<String> wrong = new ArrayList<>();
        for (String[] pair : pairs) {
            if (!pair[1].equals(names.find(pair[0]))) {
                wrong.add(pair[0] + " -> " + names.find(pair[0]));
            }
        }
        assertEquals("[]", wrong.toString());
        for (String unclear : new String[]{"Bench Press", "Bench Press (Smith Machine)", "Shrug (Barbell)",
                "Squat (Smith Machine)", "Leg Press Calf Raise", "Barbell", "()", "Running"}) {
            assertNull(unclear, names.find(unclear));
        }
    }

    @Test
    public void everyNameOfTheLibraryFindsItself() {
        ExerciseNames names = new ExerciseNames();
        ExerciseCatalog.all().forEach(exercise ->
                assertEquals(exercise.getName(), exercise.getId(), names.find(exercise.getName())));
    }

    @Test
    public void datesThatCanBeReadInTwoWaysAreNotGuessed() throws Exception {
        String monthFirst = STRONG + "03/04/2024,A,1h,Squat (Barbell),1,100,5,,,,,\n";
        assertEquals(HistoryFile.Problem.UNKNOWN_DATES, problem(monthFirst));
        Workout workout = build(monthFirst + "03/25/2024,B,1h,Squat (Barbell),1,100,5,,,,,\n").workouts.get(0);
        assertEquals("March 25 shows that the month is first",
                LocalDate.of(2024, 3, 4).toEpochDay(), workout.getEpochDay());
        assertEquals(LocalDate.of(2024, 3, 4).toEpochDay(), build(HEVY
                + "A,\"Mar 4, 2024, 5:30 PM\",,,Squat (Barbell),,,0,normal,100,5,,,\n").workouts.get(0).getEpochDay());
    }

    @Test
    public void otherFilesAreRefusedWithAReason() throws Exception {
        assertEquals(HistoryFile.Problem.NOT_A_HISTORY, problem(""));
        assertEquals(HistoryFile.Problem.NOT_A_HISTORY, problem("%PDF-1.7 something"));
        assertEquals(HistoryFile.Problem.NOT_A_HISTORY, problem("name,phone\nDana,123\n"));
        assertEquals(HistoryFile.Problem.NO_SETS, problem(STRONG));
        assertEquals(HistoryFile.Problem.NO_SETS, problem(FITNOTES + "2024-11-04,Plank,Core,,,,,,01:30,,t\n"));
        assertEquals("a broken year", HistoryFile.Problem.UNKNOWN_DATES,
                problem(STRONG + "2099-01-01,A,1h,Squat (Barbell),1,100,5,,,,,\n"));
    }

    @Test
    public void impossibleNumbersAreLeftOut() throws Exception {
        HistoryFile file = read(FITNOTES + "2024-11-02,Squat (Barbell),Legs,100,,5,,,,,wr\n"
                + "2024-11-02,Squat (Barbell),Legs,-5,,5,,,,,wr\n2024-11-02,Squat (Barbell),Legs,99999,,5,,,,,wr\n"
                + "2024-11-02,Squat (Barbell),Legs,100,,2147483647,,,,,wr\n2024-11-02,Squat (Barbell),Legs,NaN,,-3,,,,,wr\n");
        assertEquals(1, file.sets.size());
        assertEquals(4, file.leftOut);
    }

    @Test
    public void aFileSavedByExcelInUtf16() {
        assertEquals("Жим, 80", CsvTable.decode(("\uFEFF" + "Жим, 80").getBytes(StandardCharsets.UTF_16LE)).trim()
                .replace("\uFEFF", ""));
        assertEquals("Жим", CsvTable.decode("Жим".getBytes(StandardCharsets.UTF_8)));
    }

    private static HistoryFile.Problem problem(String text) {
        return assertThrows(HistoryFile.Unreadable.class, () -> read(text)).problem;
    }
}
