package com.liftlogic.app.core.model;

/**
 * The browse sections of the exercise library: Chest, Back, Shoulders, Legs, Arms, Core.
 * Every exercise belongs to exactly one, chosen from its primary muscle group, so the
 * section counts always add up to the catalog size and nothing is listed twice.
 *
 * This is a display grouping only: it is saved nowhere and never changes a plan or a log.
 */
public enum BodyGroup {
    CHEST, BACK, SHOULDERS, LEGS, ARMS, CORE;

    /** The one section of an exercise. */
    public static BodyGroup of(Exercise exercise) {
        return of(exercise.getPrimary());
    }

    public static BodyGroup of(MuscleGroup muscle) {
        if (muscle == null) {
            return CORE;
        }
        switch (muscle) {
            case CHEST:
                return CHEST;
            case BACK:
                return BACK;
            case SHOULDERS:
                return SHOULDERS;
            case BICEPS:
            case TRICEPS:
            case FOREARMS:
                return ARMS;
            case QUADS:
            case HAMSTRINGS:
            case GLUTES:
            case CALVES:
                return LEGS;
            default:
                return CORE;
        }
    }

    /** Finds a section by its enum name, or null. */
    public static BodyGroup fromName(String name) {
        for (BodyGroup group : values()) {
            if (group.name().equals(name)) {
                return group;
            }
        }
        return null;
    }
}
