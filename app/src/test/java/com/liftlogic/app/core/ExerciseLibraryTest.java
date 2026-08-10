package com.liftlogic.app.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.engine.ExerciseFit;
import com.liftlogic.app.core.model.Equipment;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.ExerciseInfo;
import com.liftlogic.app.core.model.ExerciseLibrary;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.LoadConvention;
import com.liftlogic.app.core.model.MovementPattern;
import com.liftlogic.app.core.model.MuscleRegion;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Keeps the exercise library complete and internally consistent, checks a few anatomy
 * mappings that a reviewer would expect, and pins the replacement rubric's behaviour.
 * These checks are structural; they do not replace a qualified coach's content review.
 */
public class ExerciseLibraryTest {
    @Test
    public void everyCatalogExerciseIsDocumentedAndViceVersa() {
        for (Exercise exercise : ExerciseCatalog.all()) {
            assertNotNull("no library entry for " + exercise.getId(), ExerciseLibrary.of(exercise.getId()));
        }
        for (ExerciseInfo info : ExerciseLibrary.all()) {
            assertNotNull("library entry without catalog exercise: " + info.id, ExerciseCatalog.byId(info.id));
        }
        assertEquals(ExerciseCatalog.all().size(), ExerciseLibrary.all().size());
    }

    @Test
    public void entriesHaveUsableRegions() {
        for (ExerciseInfo info : ExerciseLibrary.all()) {
            assertFalse(info.id + " needs a primary region", info.getPrimary().isEmpty());
            Set<MuscleRegion> seen = new HashSet<>();
            for (MuscleRegion region : info.getPrimary()) {
                assertTrue(info.id + " repeats " + region, seen.add(region));
            }
            for (MuscleRegion region : info.getSecondary()) {
                assertTrue(info.id + " lists " + region + " twice", seen.add(region));
            }
            assertEquals(info.id + " is not reviewed yet", ExerciseInfo.Review.PENDING, info.getReview());
        }
    }

    @Test
    public void primaryRegionsAgreeWithTheTrainingMuscle() {
        for (Exercise exercise : ExerciseCatalog.all()) {
            ExerciseInfo info = ExerciseLibrary.of(exercise.getId());
            boolean agrees = false;
            for (MuscleRegion region : info.getPrimary()) {
                agrees |= region.getGroup() == exercise.getPrimary();
            }
            assertTrue(exercise.getId() + ": primary regions don't include " + exercise.getPrimary(), agrees);
        }
    }

    @Test
    public void loadConventionMatchesHowTheEngineProgresses() {
        for (Exercise exercise : ExerciseCatalog.all()) {
            ExerciseInfo info = ExerciseLibrary.of(exercise.getId());
            assertEquals(exercise.getId(), exercise.isWeighted(), info.load.isWeighted());
            if (info.load == LoadConvention.PER_DUMBBELL) {
                assertEquals(exercise.getId(), Equipment.DUMBBELLS, exercise.getEquipment());
            }
            if (exercise.getEquipment() == Equipment.BANDS) {
                assertEquals(exercise.getId(), LoadConvention.BAND, info.load);
            }
        }
    }

    @Test
    public void namesAndAliasesNeverPointAtTwoExercises() {
        Set<String> names = new HashSet<>();
        for (Exercise exercise : ExerciseCatalog.all()) {
            assertTrue("duplicate name " + exercise.getName(), names.add(exercise.getName().toLowerCase(Locale.ROOT)));
        }
        for (ExerciseInfo info : ExerciseLibrary.all()) {
            for (String alias : info.getAliases()) {
                for (Exercise other : ExerciseCatalog.all()) {
                    if (!other.getId().equals(info.id)) {
                        assertNotEquals(info.id + " alias equals " + other.getId(),
                                other.getName().toLowerCase(Locale.ROOT), alias.toLowerCase(Locale.ROOT));
                    }
                }
            }
        }
    }

    @Test
    public void searchIgnoresCaseSpacesAndHyphens() {
        Exercise pullUp = ExerciseCatalog.byId("pull_up");
        assertTrue(ExerciseLibrary.matches(pullUp, "pull up"));
        assertTrue(ExerciseLibrary.matches(pullUp, "PULLUP"));
        assertTrue(ExerciseLibrary.matches(ExerciseCatalog.byId("romanian_deadlift"), "rdl"));
        assertFalse(ExerciseLibrary.matches(pullUp, "squat"));
    }

    @Test
    public void pressesEmphasiseTheChestWithShoulderAndTricepsHelp() {
        ExerciseInfo bench = ExerciseLibrary.of("bench_press");
        assertEquals(Collections.singletonList(MuscleRegion.CHEST), bench.getPrimary());
        assertTrue(bench.getSecondary().contains(MuscleRegion.TRICEPS));
        assertTrue(bench.getSecondary().contains(MuscleRegion.FRONT_DELTS));
        // The narrow grip moves the triceps from helper to a primary target.
        assertTrue(ExerciseLibrary.of("close_grip_bench_press").getPrimary().contains(MuscleRegion.TRICEPS));
    }

    @Test
    public void kneeDominantAndHingeVariationsDiffer() {
        ExerciseInfo squat = ExerciseLibrary.of("squat");
        ExerciseInfo rdl = ExerciseLibrary.of("romanian_deadlift");
        assertEquals(MovementPattern.SQUAT, squat.pattern);
        assertEquals(MovementPattern.HINGE, rdl.pattern);
        assertTrue(squat.getPrimary().contains(MuscleRegion.QUADS));
        assertFalse(rdl.involves(MuscleRegion.QUADS));
        assertTrue(rdl.getPrimary().contains(MuscleRegion.HAMSTRINGS));
        assertFalse(squat.getPrimary().contains(MuscleRegion.HAMSTRINGS));
    }

    @Test
    public void secondaryInvolvementIsKeptSeparate() {
        ExerciseInfo row = ExerciseLibrary.of("barbell_row");
        assertTrue(row.getSecondary().contains(MuscleRegion.BICEPS));
        assertFalse(row.getPrimary().contains(MuscleRegion.BICEPS));
        assertTrue(ExerciseLibrary.of("chin_up").getPrimary().contains(MuscleRegion.BICEPS));
    }

    @Test
    public void closestSquatAlternativesAreKneeDominant() {
        List<ExerciseFit.Candidate> ranked = ExerciseFit.rankFor(ExerciseCatalog.byId("squat"),
                new HashSet<String>(), null);
        for (int i = 0; i < 4; i++) {
            assertEquals(ranked.get(i).exercise.getId(), MovementPattern.SQUAT,
                    ExerciseLibrary.of(ranked.get(i).exercise.getId()).pattern);
            assertEquals(ExerciseFit.Label.STRONG_MATCH, ranked.get(i).label);
        }
        for (ExerciseFit.Candidate candidate : ranked) {
            if (candidate.exercise.getId().equals("romanian_deadlift")) {
                assertEquals(ExerciseFit.Label.DIFFERENT_PATTERN, candidate.label);
            }
        }
    }

    @Test
    public void rankingIsDeterministicAndRespectsBlockedAndFilters() {
        Exercise bench = ExerciseCatalog.byId("bench_press");
        Set<String> blocked = new HashSet<>(Collections.singletonList("db_bench_press"));
        List<String> first = ids(ExerciseFit.rankFor(bench, blocked, null));
        List<String> second = ids(ExerciseFit.rankFor(bench, blocked, null));
        assertEquals(first, second);
        assertFalse(first.contains("db_bench_press"));
        assertFalse(first.contains("bench_press"));

        Set<Equipment> machines = new HashSet<>(Collections.singletonList(Equipment.MACHINES));
        for (ExerciseFit.Candidate candidate : ExerciseFit.rankFor(bench, blocked, machines)) {
            assertEquals(Equipment.MACHINES, candidate.exercise.getEquipment());
        }
    }

    @Test
    public void isolationReplacementNamesTheRoleDifference() {
        ExerciseFit.Candidate fly = null;
        for (ExerciseFit.Candidate candidate : ExerciseFit.rankFor(ExerciseCatalog.byId("bench_press"),
                new HashSet<String>(), null)) {
            if (candidate.exercise.getId().equals("pec_deck")) {
                fly = candidate;
            }
        }
        assertNotNull(fly);
        boolean namesTheRole = false;
        for (ExerciseFit.Note difference : fly.differences) {
            namesTheRole |= difference.kind == ExerciseFit.NoteKind.SINGLE_JOINT;
        }
        assertTrue(namesTheRole);
        assertEquals(ExerciseFit.Label.DIFFERENT_PATTERN, fly.label);
    }

    @Test
    public void goalFitNamesContextAndAvoidsFalseCertainty() {
        assertEquals(ExerciseFit.GoalFit.STRONG_FIT,
                ExerciseFit.forRegion(ExerciseCatalog.byId("leg_extension"), MuscleRegion.QUADS));
        assertEquals(ExerciseFit.GoalFit.GOOD_FIT,
                ExerciseFit.forRegion(ExerciseCatalog.byId("bodyweight_squat"), MuscleRegion.QUADS));
        assertEquals(ExerciseFit.GoalFit.SITUATIONAL,
                ExerciseFit.forRegion(ExerciseCatalog.byId("bench_press"), MuscleRegion.TRICEPS));
        assertNull(ExerciseFit.forRegion(ExerciseCatalog.byId("bench_press"), MuscleRegion.CALVES));
    }

    @Test
    public void conventionAllowsEverythingAndKeepsSavedSteps() {
        Gym convention = Gym.conventional(null, false);
        for (Equipment item : Equipment.values()) {
            assertTrue(item.name(), convention.has(item));
        }
        assertEquals(20, convention.getBarWeight(), 1e-9);
        assertEquals(Gym.CONVENTION_ID, convention.getId());

        Gym legacy = TestData.gym(Equipment.DUMBBELLS);
        legacy.setId("home");
        legacy.setBarWeight(15);
        legacy.setDumbbellStep(1);
        Gym kept = Gym.conventional(legacy, false);
        assertTrue(kept.has(Equipment.MACHINES));
        assertEquals(15, kept.getBarWeight(), 1e-9);
        assertEquals(1, kept.getDumbbellStep(), 1e-9);
        assertEquals("home", kept.getId());
        // The saved gym itself is untouched.
        assertFalse(legacy.has(Equipment.MACHINES));
    }

    private static List<String> ids(List<ExerciseFit.Candidate> candidates) {
        List<String> result = new ArrayList<>();
        for (ExerciseFit.Candidate candidate : candidates) {
            result.add(candidate.exercise.getId());
        }
        return result;
    }
}
