package com.liftlogic.app.core.model;

/**
 * The muscle regions of the body map, the library filters and the technique notes.
 * The names are stable ids: they are saved nowhere yet, but filters and tests use them.
 *
 * The level of detail is deliberate: regions a lifter can recognise and that published
 * exercise descriptions commonly name. Deep muscles are not drawn as if they were visible
 * surface areas; the map shows approximate involvement only, never an activation share.
 */
public enum MuscleRegion {
    CHEST("Chest", View.FRONT, MuscleGroup.CHEST),
    FRONT_DELTS("Front shoulders", View.FRONT, MuscleGroup.SHOULDERS),
    SIDE_DELTS("Side shoulders", View.BOTH, MuscleGroup.SHOULDERS),
    REAR_DELTS("Rear shoulders", View.BACK, MuscleGroup.SHOULDERS),
    BICEPS("Biceps and elbow flexors", View.FRONT, MuscleGroup.BICEPS),
    TRICEPS("Triceps", View.BACK, MuscleGroup.TRICEPS),
    FOREARMS("Forearms and grip", View.BOTH, MuscleGroup.FOREARMS),
    ABS("Abs", View.FRONT, MuscleGroup.ABS),
    OBLIQUES("Obliques", View.FRONT, MuscleGroup.ABS),
    UPPER_BACK("Upper back and traps", View.BACK, MuscleGroup.BACK),
    LATS("Lats", View.BACK, MuscleGroup.BACK),
    LOWER_BACK("Lower back", View.BACK, MuscleGroup.BACK),
    GLUTES("Glutes", View.BACK, MuscleGroup.GLUTES),
    QUADS("Quads", View.FRONT, MuscleGroup.QUADS),
    ADDUCTORS("Inner thighs", View.FRONT, null),
    HAMSTRINGS("Hamstrings", View.BACK, MuscleGroup.HAMSTRINGS),
    CALVES("Calves", View.BACK, MuscleGroup.CALVES);

    /** Which drawing of the body shows the region. */
    public enum View { FRONT, BACK, BOTH }

    private final String label;
    private final View view;
    private final MuscleGroup group;

    MuscleRegion(String label, View view, MuscleGroup group) {
        this.label = label;
        this.view = view;
        this.group = group;
    }

    public String getLabel() {
        return label;
    }

    public View getView() {
        return view;
    }

    /** The training muscle group the region belongs to, or null for a region with none (inner thighs). */
    public MuscleGroup getGroup() {
        return group;
    }
}
