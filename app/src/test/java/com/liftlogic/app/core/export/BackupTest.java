package com.liftlogic.app.core.export;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.liftlogic.app.core.model.BackupState;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import org.junit.Test;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** The weekly copy may fail in any step. It must never cost a file that was good. */
public class BackupTest {
    private static final long DAY = 86_400_000L;
    private static final long NOW = 20_000 * DAY;

    /** A folder where every step can break. Like Android it gives a taken name a number. */
    private static final class FakeFolder implements BackupRun.Folder {
        final Map<String, byte[]> files = new TreeMap<>();
        /** The writing that breaks, counted from 1. */
        int breaksAt;
        boolean cutsOff;
        boolean locked;
        private int writes;

        @Override
        public String create(String name, String type) {
            String free = name;
            for (int i = 1; files.containsKey(free); i++) {
                free = name + " (" + i + ")";
            }
            files.put(free, new byte[0]);
            return free;
        }

        @Override
        public void write(String file, byte[] content) throws IOException {
            writes++;
            boolean breaks = writes == breaksAt;
            files.put(file, breaks || cutsOff ? Arrays.copyOf(content, content.length / 2) : content);
            if (breaks) {
                throw new IOException("The card was taken out");
            }
        }

        @Override
        public byte[] read(String file) throws IOException {
            if (!files.containsKey(file)) {
                throw new FileNotFoundException(file);
            }
            return files.get(file);
        }

        @Override
        public boolean exists(String file) {
            return files.containsKey(file);
        }

        @Override
        public boolean delete(String file) {
            return !locked && files.remove(file) != null;
        }
    }

    private final FakeFolder folder = new FakeFolder();
    private BackupState state = new BackupState();
    private String saved;

    private static BackupRun.Copy copy(int workouts, boolean onlyFromPhone) {
        List<Workout> all = new ArrayList<>();
        for (int i = 0; i < workouts; i++) {
            Workout workout = new Workout();
            workout.setId("w" + i);
            workout.setEpochDay(1000 + i);
            workout.setDateMillis((1000 + i) * DAY);
            workout.setFinished(true);
            SetEntry set = new SetEntry("squat", 100 + i, 5, 2, workout.getDateMillis());
            // Else every set gets a new random id, and the same account would look changed.
            set.setId("s" + i);
            workout.getSets().add(set);
            all.add(workout);
        }
        DataReport report = DataReport.of(all);
        String json = AccountFile.write(report, Collections.singletonMap("name", "Dana"),
                Collections.singletonMap("workouts", new ArrayList<Object>(all)), Instant.ofEpochMilli(NOW + workouts));
        return new BackupRun.Copy(json, SetsTable.write(all, id -> id, ZoneOffset.UTC), report, onlyFromPhone);
    }

    private void save(int workouts, int week) throws IOException {
        long now = NOW + week * 7 * DAY;
        new BackupRun(folder, state, () -> saved = new Gson().toJson(state))
                .save(copy(workouts, false), LocalDate.ofEpochDay(now / DAY), now);
    }

    @Test
    public void aCopyIsDueAfterAWeek() {
        assertTrue("the first one", BackupPlan.isDue(state, NOW));
        state.copiedMillis = NOW;
        state.checkedMillis = NOW;
        assertFalse(BackupPlan.isDue(state, NOW + 6 * DAY));
        assertTrue(BackupPlan.isDue(state, NOW + 7 * DAY));
        assertTrue("the phone was off for a day", BackupPlan.isDue(state, NOW + 8 * DAY));
        assertTrue("the clock went back a year", BackupPlan.isDue(state, NOW - 365 * DAY));
        state.checkedMillis = NOW + 7 * DAY;
        assertFalse("nothing was new last week", BackupPlan.isDue(state, NOW + 8 * DAY));
        state.problem = BackupState.Problem.NOT_WRITTEN.name();
        assertTrue("the page says that tomorrow tries again", BackupPlan.isDue(state, NOW + 8 * DAY));
    }

    @Test
    public void aCheckWithoutInternetDoesNotPutTheWholeOneOffForAWeek() throws IOException {
        save(5, 0);
        BackupRun run = new BackupRun(folder, state, () -> { });
        run.save(copy(5, true), LocalDate.ofEpochDay(20_001), NOW + DAY);
        assertTrue("the page says that only the phone was asked", state.checkedOnPhone);
        assertFalse("the copy itself is a whole one", state.onlyFromPhone);
        assertTrue(BackupPlan.isDue(state, NOW + 2 * DAY));
        run.save(copy(5, false), LocalDate.ofEpochDay(20_002), NOW + 2 * DAY);
        assertFalse(state.checkedOnPhone);
        assertFalse(BackupPlan.isDue(state, NOW + 3 * DAY));
        assertEquals("nothing was new, so there is still one pair", 2, folder.files.size());
    }

    @Test
    public void withoutInternetThePhoneAloneIsEnoughAfterTwoWeeks() {
        state.turnedOnMillis = NOW;
        assertFalse(BackupPlan.mayUsePhoneOnly(state, NOW + 13 * DAY));
        assertTrue(BackupPlan.mayUsePhoneOnly(state, NOW + 14 * DAY));
        state.copiedMillis = NOW + 7 * DAY;
        assertFalse(BackupPlan.mayUsePhoneOnly(state, NOW + 14 * DAY));
    }

    @Test
    public void theUserIsWarnedOnceAfterThreeWeeks() {
        state.on = true;
        assertFalse("never turned on", BackupPlan.mustWarn(state, NOW));
        state.turnedOnMillis = NOW;
        assertFalse(BackupPlan.mustWarn(state, NOW + 20 * DAY));
        assertTrue(BackupPlan.mustWarn(state, NOW + 21 * DAY));
        state.warned = true;
        assertFalse(BackupPlan.mustWarn(state, NOW + 60 * DAY));
        state.warned = false;
        state.on = false;
        assertFalse("turned off", BackupPlan.mustWarn(state, NOW + 60 * DAY));
    }

    @Test
    public void fourPairsStayAndAFileOfTheUserWithSuchANameToo() throws IOException {
        folder.files.put("liftlogic-2020-01-01.json", new byte[]{1});
        for (int week = 0; week < 7; week++) {
            save(10 + week, week);
            assertTrue(state.pairs.size() <= BackupPlan.KEEP);
        }
        assertEquals("four pairs and the file of the user", 9, folder.files.size());
        assertTrue(folder.files.containsKey("liftlogic-2020-01-01.json"));
        assertEquals(16, state.workouts);
        assertEquals(16, state.sets);
        assertFalse(state.fewer);
        assertEquals("what is remembered on the phone", new Gson().toJson(state), saved);
        String last = state.pairs.get(3).json;
        assertEquals(copy(16, false).report.toString(),
                AccountFile.reportOf(new String(folder.read(last), StandardCharsets.UTF_8)).toString());
    }

    @Test
    public void nothingNewWritesNoFile() throws IOException {
        save(5, 0);
        save(5, 1);
        assertEquals(2, folder.files.size());
        assertEquals("the date of the copy stays", NOW, state.copiedMillis);
        assertEquals(NOW + 7 * DAY, state.checkedMillis);
        folder.files.remove(state.pairs.get(0).table);
        save(5, 2);
        assertEquals("a file was deleted by hand, so both are written again", NOW + 14 * DAY, state.copiedMillis);
    }

    @Test
    public void afterALossTheOlderCopiesStay() throws IOException {
        for (int week = 0; week < 5; week++) {
            save(10 + week, week);
        }
        save(3, 5);
        assertTrue(state.fewer);
        assertEquals("the four older pairs and the new one", 5, state.pairs.size());
        for (int week = 6; week < 14; week++) {
            save(week - 2, week);
        }
        assertFalse("only the week of the loss is told", state.fewer);
        long full = state.pairs.stream().filter(pair -> pair.workouts > 11).count();
        assertEquals("pairs with more workouts than now are kept", 3, full);
        assertEquals(2 * state.pairs.size(), folder.files.size());
    }

    @Test
    public void aBreakInTheMiddleLeavesNothingAndKeepsTheOldCopy() throws IOException {
        save(5, 0);
        String before = new Gson().toJson(state);
        for (int step = 1; step <= 2; step++) {
            folder.breaksAt = folder.writes + step;
            assertThrows(IOException.class, () -> save(6, 1));
            assertEquals("only the first pair", 2, folder.files.size());
            assertEquals(before, new Gson().toJson(state));
        }
        folder.breaksAt = 0;
        folder.cutsOff = true;
        assertThrows("written without an error and still cut off", IOException.class, () -> save(6, 1));
        assertEquals(before, new Gson().toJson(state));
        assertEquals(2, folder.files.size());
    }

    @Test
    public void aFileOfARunThatWasKilledIsDeletedByTheNextOne() throws IOException {
        save(5, 0);
        state.unfinished.add(folder.create("liftlogic-half.json", ""));
        state = new Gson().fromJson(new Gson().toJson(state), BackupState.class);
        save(5, 1);
        assertFalse(folder.files.containsKey("liftlogic-half.json"));
        assertTrue(state.unfinished.isEmpty());
        assertEquals(2, folder.files.size());
    }

    @Test
    public void anOldFileThatCannotBeDeletedNowIsNotForgotten() throws IOException {
        folder.locked = true;
        for (int week = 0; week < 6; week++) {
            save(10 + week, week);
        }
        assertEquals(6, state.pairs.size());
        folder.locked = false;
        save(20, 6);
        assertEquals(BackupPlan.KEEP, state.pairs.size());
        assertEquals(2 * BackupPlan.KEEP, folder.files.size());
    }

    @Test
    public void aWholeCopyReplacesOneThatWasOnlyFromThePhone() throws IOException {
        BackupRun run = new BackupRun(folder, state, () -> { });
        run.save(copy(5, true), LocalDate.ofEpochDay(20_000), NOW);
        assertTrue(state.onlyFromPhone);
        run.save(copy(5, false), LocalDate.ofEpochDay(20_007), NOW + 7 * DAY);
        assertFalse(state.onlyFromPhone);
        assertEquals(2, state.pairs.size());
    }

    @Test
    public void twoCopiesOfOneDayAreTwoPairs() throws IOException {
        save(5, 0);
        save(6, 0);
        assertEquals(4, folder.files.size());
        assertNotEquals(state.pairs.get(0).json, state.pairs.get(1).json);
    }

    @Test
    public void theTimeAndTheOrderOfTheFieldsAreNoChange() {
        String one = "{\"exportedAt\":\"a\",\"profile\":{\"b\":1,\"a\":[{\"y\":1,\"x\":2}]}}";
        String other = "{\"profile\":{\"a\":[{\"x\":2,\"y\":1}],\"b\":1},\"exportedAt\":\"later\"}";
        assertEquals(AccountFile.fingerprint(one), AccountFile.fingerprint(other));
        assertNotEquals(AccountFile.fingerprint(one), AccountFile.fingerprint(other.replace("\"b\":1", "\"b\":2")));
    }

    @Test
    public void anotherFolderStartsAnew() throws IOException {
        save(5, 0);
        state.moveTo("content://other");
        assertTrue("the old files are not ours to delete any more", state.pairs.isEmpty());
        assertEquals(NOW, state.copiedMillis);
    }
}
