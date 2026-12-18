package com.liftlogic.app.core.model;

/**
 * An exercise the user added, usually while importing an own program that
 * names a movement the built-in library does not have.
 * Saved in Firestore inside the user profile.
 */
public class CustomExercise {

    private String id;
    private String name;
    /** A name of a {@link MuscleGroup} value. */
    private String muscle;
    /** A name of an {@link Equipment} value. */
    private String equipment;
    private boolean weighted = true;

    /** Empty constructor, Firestore needs it to build the object. */
    public CustomExercise() {
    }

    public CustomExercise(String id, String name, String muscle, String equipment, boolean weighted) {
        this.id = id;
        this.name = name;
        this.muscle = muscle;
        this.equipment = equipment;
        this.weighted = weighted;
    }

    /** Builds the object the engines work with. Unknown names fall back to safe defaults. */
    public Exercise toExercise() {
        MuscleGroup primary = MuscleGroup.fromName(muscle);
        if (primary == null) {
            primary = MuscleGroup.CHEST;
        }
        Equipment item;
        try {
            item = Equipment.valueOf(equipment);
        } catch (RuntimeException unknown) {
            item = weighted ? Equipment.MACHINES : Equipment.BODYWEIGHT;
        }
        return weighted
                ? new LoadedExercise(id, name, item, primary, 8, 12, false)
                : new BodyweightExercise(id, name, item, primary, 8, 15, false);
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getMuscle() {
        return muscle;
    }

    public void setMuscle(String muscle) {
        this.muscle = muscle;
    }

    public String getEquipment() {
        return equipment;
    }

    public void setEquipment(String equipment) {
        this.equipment = equipment;
    }

    public boolean isWeighted() {
        return weighted;
    }

    public void setWeighted(boolean weighted) {
        this.weighted = weighted;
    }
}
