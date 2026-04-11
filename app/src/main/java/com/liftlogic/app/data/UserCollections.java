package com.liftlogic.app.data;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Every collection under users/{uid}. The export copies all of them and the deletion of an account
 * empties all of them, so a new collection must be added here. A test compares this list with the code.
 */
public final class UserCollections {

    public static final String WORKOUTS = "workouts";

    public static final List<String> ALL = Collections.unmodifiableList(Arrays.asList(
            WORKOUTS, "days", "measurements", "strengthRecords", "gyms", "plans"));

    private UserCollections() {
    }
}
