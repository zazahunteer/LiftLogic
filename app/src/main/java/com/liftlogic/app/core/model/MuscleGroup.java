package com.liftlogic.app.core.model;

/**
 * The muscle groups the app tracks.
 */
public enum MuscleGroup {
    CHEST("Chest"),
    BACK("Back"),
    SHOULDERS("Shoulders"),
    BICEPS("Biceps"),
    TRICEPS("Triceps"),
    FOREARMS("Forearms"),
    QUADS("Quads"),
    HAMSTRINGS("Hamstrings"),
    GLUTES("Glutes"),
    CALVES("Calves"),
    ABS("Abs");

    private final String label;

    MuscleGroup(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** Small muscles need fewer weekly sets than big ones. */
    public boolean isSmall() {
        return this == FOREARMS || this == CALVES || this == ABS;
    }
}
