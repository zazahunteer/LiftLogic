package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.liftlogic.app.core.export.AccountFile;
import com.liftlogic.app.core.model.UserProfile;

import org.junit.Test;

import java.time.Instant;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The user's own note on an exercise: what is kept, and that nobody else's change removes it. */
public class ExerciseNotesTest {
    private static final Gson JSON = new Gson();
    private static final String PROFILE = "profile";

    /** The profile as a version without notes knows it. */
    private static final class OldProfile {
        private String units = "KG";
    }

    @Test
    public void anOldProfileHasNoNotes() {
        UserProfile old = JSON.fromJson("{\"name\":\"A\"}", UserProfile.class);
        assertNull(ExerciseNotes.of(old, "squat"));
        UserProfile emptied = JSON.fromJson("{\"exerciseNotes\":null}", UserProfile.class);
        emptied.setExerciseNotes(null);
        assertNull(ExerciseNotes.of(emptied, "squat"));
    }

    @Test
    public void aNoteIsWrittenChangedRemovedAndBroughtBack() {
        UserProfile profile = new UserProfile();
        ExerciseNotes.put(profile, "bench_press", "Rack on 6");
        assertEquals("Rack on 6", ExerciseNotes.of(profile, "bench_press"));
        assertNull("another exercise has its own note", ExerciseNotes.of(profile, "incline_press"));

        ExerciseNotes.put(profile, "bench_press", "Rack on 7");
        assertEquals("Rack on 7", ExerciseNotes.of(profile, "bench_press"));

        ExerciseNotes.put(profile, "bench_press", ExerciseNotes.clean("  \n "));
        assertNull(ExerciseNotes.of(profile, "bench_press"));
        assertTrue("an empty note takes no place", profile.getExerciseNotes().isEmpty());

        ExerciseNotes.put(profile, "bench_press", "Rack on 7");
        assertEquals("Rack on 7", ExerciseNotes.of(profile, "bench_press"));
    }

    @Test
    public void linesStayAndEdgesGo() {
        assertEquals("Rack on 6\npinky on the ring", ExerciseNotes.clean(" Rack on 6\r\npinky on the ring\n"));
        assertEquals("מתקן על 6", ExerciseNotes.clean("מתקן על 6 "));
        assertNull(ExerciseNotes.clean(null));
    }

    @Test
    public void twoHundredSignsAreTheMost() {
        String longest = String.join("", Collections.nCopies(ExerciseNotes.LONGEST, "a"));
        assertEquals(longest, ExerciseNotes.clean(longest));
        assertEquals(longest, ExerciseNotes.clean(longest + "b"));
        String emojiAtTheEnd = longest.substring(1) + "\uD83D\uDCAA";
        assertEquals("half a sign is no sign", longest.substring(1), ExerciseNotes.clean(emojiAtTheEnd));
    }

    /** Both phones wrote one note without internet. Each sends its own note only, so the account gets both. */
    @Test
    public void notesOfTwoPhonesStay() {
        Map<String, String> account = new HashMap<>();
        for (String[] write : new String[][]{{"squat", "Heels up"}, {"my.own/lift", "Seat on 4"}}) {
            UserProfile phone = new UserProfile();
            FieldChanges changes = new FieldChanges();
            changes.remember(PROFILE, phone);
            ExerciseNotes.put(phone, write[0], write[1]);
            account.put(write[0], write[1]);
            changes.remember(PROFILE, phone, "exerciseNotes");

            phone.setUnits("LB");
            assertEquals("the next save of the profile leaves the notes alone", Collections.singletonList("units"),
                    changes.since(PROFILE, phone, new UserProfile()));
        }
        assertEquals("Heels up", account.get("squat"));
        assertEquals("Seat on 4", account.get("my.own/lift"));
    }

    @Test
    public void aNoteDoesNotHideAnotherChangeThatIsNotSavedYet() {
        UserProfile profile = new UserProfile();
        FieldChanges changes = new FieldChanges();
        changes.remember(PROFILE, profile);
        profile.setName("B");
        ExerciseNotes.put(profile, "squat", "Heels up");
        changes.remember(PROFILE, profile, "exerciseNotes");
        assertEquals(Collections.singletonList("name"), changes.since(PROFILE, profile, new UserProfile()));

        profile.setName(null);
        profile.setGroupId("g");
        changes.remember(PROFILE, profile, "groupId");
        profile.setGroupId(null);
        changes.remember(PROFILE, profile, "groupId");
        assertTrue("a field that is empty again", changes.since(PROFILE, profile, new UserProfile()).isEmpty());
    }

    /** A phone with an older version sends the fields it changed. It does not know the notes, so it can not name them. */
    @Test
    public void anOlderVersionDoesNotRemoveTheNotes() {
        JsonObject account = JSON.fromJson("{\"units\":\"KG\",\"exerciseNotes\":{\"squat\":\"Heels up\"}}",
                JsonObject.class);
        OldProfile old = JSON.fromJson(account, OldProfile.class);
        FieldChanges changes = new FieldChanges();
        changes.remember(PROFILE, old);
        old.units = "LB";
        List<String> sent = changes.since(PROFILE, old, new OldProfile());
        assertEquals(Collections.singletonList("units"), sent);
        for (String field : sent) {
            account.add(field, JSON.toJsonTree(old).getAsJsonObject().get(field));
        }
        assertEquals("Heels up", ExerciseNotes.of(JSON.fromJson(account, UserProfile.class), "squat"));
    }

    @Test
    public void theFullCopyHoldsTheNotes() {
        UserProfile profile = new UserProfile();
        ExerciseNotes.put(profile, "squat", "Heels up");
        Map<String, Object> document = new HashMap<>();
        document.put("exerciseNotes", profile.getExerciseNotes());
        String file = AccountFile.write(null, document, new HashMap<>(), Instant.EPOCH);
        assertTrue(file.contains("Heels up"));
    }
}
