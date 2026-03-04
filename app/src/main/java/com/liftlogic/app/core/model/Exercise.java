package com.liftlogic.app.core.model;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Base class of all exercises. The subclasses differ in how the weight
 * can be changed: with plates, with fixed steps, or not at all.
 */
public abstract class Exercise {

    private static final double PRIMARY_SHARE = 1.0;
    private static final double SECONDARY_SHARE = 0.5;

    private final String id;
    private final String name;
    private final MuscleGroup primary;
    private final List<MuscleGroup> secondary;
    private final Equipment equipment;
    private final int minReps;
    private final int maxReps;
    private final boolean compound;

    protected Exercise(String id, String name, Equipment equipment, MuscleGroup primary,
                       int minReps, int maxReps, boolean compound, MuscleGroup... secondary) {
        this.id = id;
        this.name = name;
        this.equipment = equipment;
        this.primary = primary;
        this.minReps = minReps;
        this.maxReps = maxReps;
        this.compound = compound;
        this.secondary = Collections.unmodifiableList(Arrays.asList(secondary));
    }

    /** True when the exercise is done with an outside weight that can go up. */
    public abstract boolean isWeighted();

    /**
     * How much one set of this exercise counts for a muscle:
     * 1 for the main muscle, 0.5 for a helping muscle, 0 for the rest.
     */
    public double muscleShare(MuscleGroup muscle) {
        if (muscle == primary) {
            return PRIMARY_SHARE;
        }
        return secondary.contains(muscle) ? SECONDARY_SHARE : 0;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public MuscleGroup getPrimary() {
        return primary;
    }

    public List<MuscleGroup> getSecondary() {
        return secondary;
    }

    public Equipment getEquipment() {
        return equipment;
    }

    /** The lower end of the rep range. */
    public int getMinReps() {
        return minReps;
    }

    /** The upper end of the rep range. When it is reached the weight goes up. */
    public int getMaxReps() {
        return maxReps;
    }

    /** True for exercises that move more than one joint, like a squat. */
    public boolean isCompound() {
        return compound;
    }
}
