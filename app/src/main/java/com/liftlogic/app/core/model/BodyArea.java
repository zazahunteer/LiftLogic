package com.liftlogic.app.core.model;

import java.util.ArrayList;
import java.util.List;

/** Where a joint or an injury can hurt. It is not a diagnosis, only the place the user pointed at. */
public enum BodyArea {
    NECK, SHOULDER, ELBOW, WRIST, LOWER_BACK, HIP, KNEE, ANKLE;

    /** Reads saved names. Unknown ones, for example from a newer version, are left out. */
    public static List<BodyArea> fromNames(List<String> names) {
        List<BodyArea> areas = new ArrayList<>();
        if (names != null) {
            for (BodyArea area : values()) {
                if (names.contains(area.name())) {
                    areas.add(area);
                }
            }
        }
        return areas;
    }
}
