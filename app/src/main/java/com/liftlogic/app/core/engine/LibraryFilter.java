package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.Equipment;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.MovementPattern;
import com.liftlogic.app.core.model.MuscleRegion;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * The exercise library's filters: muscle region, equipment and movement pattern. Inside one facet
 * the choices are combined with OR (Chest or Triceps); the facets are combined with AND (and
 * Dumbbells).
 */
public final class LibraryFilter {

    public final Set<MuscleRegion> regions = EnumSet.noneOf(MuscleRegion.class);
    public final Set<Equipment> equipment = EnumSet.noneOf(Equipment.class);
    public final Set<MovementPattern> patterns = EnumSet.noneOf(MovementPattern.class);

    public LibraryFilter copy() {
        LibraryFilter copy = new LibraryFilter();
        copy.regions.addAll(regions);
        copy.equipment.addAll(equipment);
        copy.patterns.addAll(patterns);
        return copy;
    }

    public boolean isEmpty() {
        return size() == 0;
    }

    /** How many choices are applied in total. */
    public int size() {
        return regions.size() + equipment.size() + patterns.size();
    }

    public void clear() {
        regions.clear();
        equipment.clear();
        patterns.clear();
    }

    /** @param found the exercises whose name fits the search text; it knows the language of the screen */
    public List<Exercise> apply(List<Exercise> all, Predicate<Exercise> found) {
        List<Exercise> shown = new ArrayList<>();
        return shown;
    }

    /** A compact text form for saved state: "R:CHEST,TRICEPS;E:DUMBBELLS;P:". */
    public String encode() {
        return "R:" + join(regions) + ";E:" + join(equipment) + ";P:" + join(patterns);
    }

    /** Reads {@link #encode()}; unknown names (from an older or newer version) are skipped. */
    public static LibraryFilter decode(String text) {
        LibraryFilter filter = new LibraryFilter();
        if (text == null) {
            return filter;
        }
        for (String part : text.split(";")) {
            int colon = part.indexOf(':');
            if (colon < 0) {
                continue;
            }
            String kind = part.substring(0, colon);
            for (String name : part.substring(colon + 1).split(",")) {
                if (name.isEmpty()) {
                    continue;
                }
                try {
                    if (kind.equals("R")) {
                        filter.regions.add(MuscleRegion.valueOf(name));
                    } else if (kind.equals("E")) {
                        filter.equipment.add(Equipment.valueOf(name));
                    } else if (kind.equals("P")) {
                        filter.patterns.add(MovementPattern.valueOf(name));
                    }
                } catch (IllegalArgumentException unknown) {
                    // A value this version doesn't know: leave it out.
                }
            }
        }
        return filter;
    }

    private static String join(Set<? extends Enum<?>> values) {
        StringBuilder text = new StringBuilder();
        for (Enum<?> value : values) {
            if (text.length() > 0) {
                text.append(',');
            }
            text.append(value.name());
        }
        return text.toString();
    }
}
