package com.liftlogic.app.data;

/** The cloud collections of the signed-in user. Another user gets a new object, so late answers can be told apart. */
final class Stores {
    final UserRepository users;
    final WorkoutRepository workouts;

    Stores(String uid) {
        users = new UserRepository(uid);
        workouts = new WorkoutRepository(uid);
    }
}
