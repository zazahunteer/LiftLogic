package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.model.BodyGroup;
import com.liftlogic.app.core.model.Equipment;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.ExerciseLibrary;
import com.liftlogic.app.core.model.MovementPattern;
import com.liftlogic.app.core.model.MuscleRegion;

import org.junit.Test;

import java.util.EnumMap;
import java.util.List;
import java.util.function.Predicate;
import java.util.Map;

/**
 * The library's filters and browse sections: OR inside a facet, AND across facets, a stable
 * fit ranking, saved-state round trips, and one section per exercise.
 */
public class LibraryFilterTest {

    private static List<Exercise> all() {
        return ExerciseCatalog.all();
    }

    @Test
    public void emptyFilterAndQueryShowEverything() {
        assertEquals(all().size(), new LibraryFilter().apply(all(), named("")).size());
    }

    @Test
    public void choicesInOneFacetAreCombinedWithOr() {
        LibraryFilter dumbbells = new LibraryFilter();
        dumbbells.equipment.add(Equipment.DUMBBELLS);
        LibraryFilter cable = new LibraryFilter();
        cable.equipment.add(Equipment.CABLE);
        LibraryFilter both = new LibraryFilter();
        both.equipment.add(Equipment.DUMBBELLS);
        both.equipment.add(Equipment.CABLE);
        assertEquals(dumbbells.apply(all(), named("")).size() + cable.apply(all(), named("")).size(),
                both.apply(all(), named("")).size());
    }

    @Test
    public void facetsAreCombinedWithAnd() {
        LibraryFilter filter = new LibraryFilter();
        filter.equipment.add(Equipment.DUMBBELLS);
        filter.patterns.add(MovementPattern.HORIZONTAL_PUSH);
        List<Exercise> shown = filter.apply(all(), named(""));
        assertFalse(shown.isEmpty());
        for (Exercise exercise : shown) {
            assertEquals(Equipment.DUMBBELLS, exercise.getEquipment());
            assertEquals(MovementPattern.HORIZONTAL_PUSH, ExerciseLibrary.of(exercise.getId()).pattern);
        }
        assertTrue(shown.contains(ExerciseCatalog.byId("db_bench_press")));
        assertFalse(shown.contains(ExerciseCatalog.byId("bench_press")));
    }

    @Test
    public void oneMuscleRanksByFitAndKeepsCatalogOrderInsideALevel() {
        LibraryFilter filter = new LibraryFilter();
        filter.regions.add(MuscleRegion.CHEST);
        List<Exercise> shown = filter.apply(all(), named(""));
        assertFalse(shown.isEmpty());
        for (int i = 1; i < shown.size(); i++) {
            ExerciseFit.GoalFit before = filter.bestFit(shown.get(i - 1));
            ExerciseFit.GoalFit after = filter.bestFit(shown.get(i));
            assertNotNull(before);
            assertTrue(before.ordinal() <= after.ordinal());
            if (before == after) {
                assertTrue(all().indexOf(shown.get(i - 1)) < all().indexOf(shown.get(i)));
            }
        }
    }

    @Test
    public void queryAndFiltersWorkTogether() {
        LibraryFilter filter = new LibraryFilter();
        filter.equipment.add(Equipment.BARBELL);
        List<Exercise> shown = filter.apply(all(), named("bench"));
        assertTrue(shown.contains(ExerciseCatalog.byId("bench_press")));
        assertTrue(shown.contains(ExerciseCatalog.byId("close_grip_bench_press")));
        assertFalse(shown.contains(ExerciseCatalog.byId("db_bench_press")));
    }

    @Test
    public void searchMatchesFromTheStartOfAWord() {
        List<Exercise> rows = new LibraryFilter().apply(all(), named("row"));
        assertTrue(rows.contains(ExerciseCatalog.byId("barbell_row")));
        assertTrue(rows.contains(ExerciseCatalog.byId("seated_cable_row")));
        // "narrow" contains "row", but no word starts with it.
        assertFalse(rows.contains(ExerciseCatalog.byId("close_grip_push_up")));
        assertTrue(new LibraryFilter().apply(all(), named("pull up")).contains(ExerciseCatalog.byId("pull_up")));
        assertTrue(new LibraryFilter().apply(all(), named("pullup")).contains(ExerciseCatalog.byId("pull_up")));
        assertTrue(new LibraryFilter().apply(all(), named("Bench")).contains(ExerciseCatalog.byId("db_bench_press")));
    }

    @Test
    public void encodeAndDecodeRoundTrip() {
        LibraryFilter filter = new LibraryFilter();
        filter.regions.add(MuscleRegion.TRICEPS);
        filter.regions.add(MuscleRegion.CHEST);
        filter.equipment.add(Equipment.CABLE);
        filter.patterns.add(MovementPattern.DIP);
        LibraryFilter back = LibraryFilter.decode(filter.encode());
        assertEquals(filter.regions, back.regions);
        assertEquals(filter.equipment, back.equipment);
        assertEquals(filter.patterns, back.patterns);
        assertEquals(4, back.size());
    }

    @Test
    public void decodeSkipsUnknownValuesAndBrokenText() {
        LibraryFilter filter = LibraryFilter.decode("R:CHEST,NOT_A_MUSCLE;E:;X:1;P:HINGE");
        assertEquals(1, filter.regions.size());
        assertEquals(1, filter.patterns.size());
        assertTrue(LibraryFilter.decode(null).isEmpty());
        assertTrue(LibraryFilter.decode("garbage").isEmpty());
    }

    @Test
    public void everyExerciseHasExactlyOneBrowseSection() {
        Map<BodyGroup, Integer> counts = new EnumMap<>(BodyGroup.class);
        for (Exercise exercise : all()) {
            BodyGroup group = BodyGroup.of(exercise);
            assertNotNull(exercise.getId(), group);
            counts.put(group, counts.containsKey(group) ? counts.get(group) + 1 : 1);
        }
        int total = 0;
        for (int count : counts.values()) {
            total += count;
        }
        assertEquals(all().size(), total);
        for (BodyGroup group : BodyGroup.values()) {
            assertTrue(group + " has no exercises", counts.containsKey(group));
        }
    }

    private static Predicate<Exercise> named(String query) {
        return exercise -> ExerciseLibrary.matches(exercise, query);
    }
}
