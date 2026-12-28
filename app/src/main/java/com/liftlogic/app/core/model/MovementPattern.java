package com.liftlogic.app.core.model;

/**
 * The movement family of an exercise. Replacement ranking and the library filters use it:
 * two exercises of the same pattern can usually fill the same slot of a program.
 */
public enum MovementPattern {
    HORIZONTAL_PUSH("Horizontal push", "push"),
    VERTICAL_PUSH("Vertical push", "push"),
    DIP("Dip", "push"),
    CHEST_FLY("Chest fly", "push"),
    HORIZONTAL_PULL("Horizontal pull", "pull"),
    VERTICAL_PULL("Vertical pull", "pull"),
    SHOULDER_EXTENSION("Straight-arm pull", "pull"),
    SHRUG("Shrug", "pull"),
    SHOULDER_ABDUCTION("Lateral raise", "shoulders"),
    REAR_DELT("Rear-shoulder pull", "shoulders"),
    SQUAT("Knee-dominant squat", "legs"),
    LUNGE("Single-leg knee-dominant", "legs"),
    KNEE_EXTENSION("Knee extension", "legs"),
    HINGE("Hip hinge", "legs"),
    HIP_EXTENSION("Hip extension", "legs"),
    HIP_ABDUCTION("Hip abduction", "legs"),
    KNEE_FLEXION("Knee flexion", "legs"),
    CALF("Calf raise", "legs"),
    ELBOW_FLEXION("Elbow flexion", "arms"),
    ELBOW_EXTENSION("Elbow extension", "arms"),
    WRIST("Wrist and grip", "arms"),
    TRUNK_FLEXION("Trunk flexion", "trunk"),
    TRUNK_STABILITY("Trunk stability", "trunk");

    private final String label;
    /** A coarser family for the library filter: push, pull, shoulders, legs, arms, trunk. */
    private final String family;

    MovementPattern(String label, String family) {
        this.label = label;
        this.family = family;
    }

    public String getLabel() {
        return label;
    }

    public String getFamily() {
        return family;
    }
}
