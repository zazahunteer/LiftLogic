package com.liftlogic.app.core.model;

/**
 * What the logged number of an exercise means. Two exercises with different conventions
 * are never compared load for load: a machine stack, a landmine bar end and a free barbell
 * are not the same kilograms.
 *
 * The app's stored rule: a dumbbell exercise logs the weight of ONE
 * dumbbell, and volume is weight x reps without doubling.
 */
public enum LoadConvention {
    BAR_TOTAL("Total on the bar, the bar included", true),
    PER_DUMBBELL("Weight of one dumbbell", true),
    SINGLE_IMPLEMENT("Weight of the one dumbbell or kettlebell you hold", true),
    MACHINE("Machine setting; machines differ, so compare only on the same machine", true),
    LANDMINE("Plates on the bar end; not comparable with a full barbell", true),
    BODYWEIGHT("Body weight; reps are the measure", false),
    BAND("Band tension isn’t recorded as weight; reps are the measure", false);

    private final String label;
    /** True when the logged weight is meaningful for this convention. */
    private final boolean weighted;

    LoadConvention(String label, boolean weighted) {
        this.label = label;
        this.weighted = weighted;
    }

    public String getLabel() {
        return label;
    }

    public boolean isWeighted() {
        return weighted;
    }
}
