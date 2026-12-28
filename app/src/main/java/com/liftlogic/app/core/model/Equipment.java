package com.liftlogic.app.core.model;

/**
 * Equipment that a gym can have. Every exercise needs exactly one of these.
 */
public enum Equipment {
    BARBELL("Barbell and plates"),
    DUMBBELLS("Dumbbells"),
    CABLE("Cable station"),
    MACHINES("Machines"),
    PULLUP_BAR("Pull-up bar"),
    DIP_BARS("Dip bars"),
    BODYWEIGHT("No equipment"),
    // Came with the larger library. Saved gyms store names, so this is additive.
    KETTLEBELL("Kettlebell"),
    BANDS("Resistance band");

    private final String label;

    Equipment(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
