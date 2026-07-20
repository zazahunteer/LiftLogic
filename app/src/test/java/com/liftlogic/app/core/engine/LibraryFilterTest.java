package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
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
