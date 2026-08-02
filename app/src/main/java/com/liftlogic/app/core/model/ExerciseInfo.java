package com.liftlogic.app.core.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Everything the library, technique sheet, body map and replacement screen know about one
 * catalog exercise, beyond what the training engine needs ({@link Exercise}).
 *
 * The same object is shown in Plan, the library, replacement previews and the workout, so an
 * exercise reads the same everywhere. Only the actions around it change with the context.
 */
public final class ExerciseInfo {

    /**
     * Who has checked the text and the body-map regions. Every entry
     * is PENDING: the cues were written from common coaching instruction for this
     * app and no qualified coach or anatomist has reviewed them yet.
     */
    public enum Review { PENDING, REVIEWED }

    public final String id;
    public final MovementPattern pattern;
    public final LoadConvention load;
    public final boolean unilateral;
    final List<MuscleRegion> primary = new ArrayList<>();
    final List<MuscleRegion> secondary = new ArrayList<>();
    final List<String> aliases = new ArrayList<>();

    Review review = Review.PENDING;

    ExerciseInfo(String id, MovementPattern pattern, LoadConvention load, boolean unilateral) {
        this.id = id;
        this.pattern = pattern;
        this.load = load;
        this.unilateral = unilateral;
    }

    ExerciseInfo primary(MuscleRegion... regions) {
        primary.addAll(Arrays.asList(regions));
        return this;
    }

    ExerciseInfo secondary(MuscleRegion... regions) {
        secondary.addAll(Arrays.asList(regions));
        return this;
    }

    ExerciseInfo aka(String... names) {
        aliases.addAll(Arrays.asList(names));
        return this;
    }

    public List<MuscleRegion> getPrimary() {
        return Collections.unmodifiableList(primary);
    }

    public List<MuscleRegion> getSecondary() {
        return Collections.unmodifiableList(secondary);
    }

    public List<String> getAliases() {
        return Collections.unmodifiableList(aliases);
    }

    public Review getReview() {
        return review;
    }

    /** True when the region is a primary or secondary target. */
    public boolean involves(MuscleRegion region) {
        return primary.contains(region) || secondary.contains(region);
    }
}
