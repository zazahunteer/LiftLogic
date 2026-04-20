package com.liftlogic.app.data;

import com.liftlogic.app.core.engine.FieldChanges;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.Workout;

import java.util.List;

/** Joins the copy of the server with the data that is on the screen now. */
final class FreshCopy {
    private final AppData data;
    private final Stores stores;

    FreshCopy(AppData data, Stores stores) {
        this.data = data;
        this.stores = stores;
    }

    private void applyGyms(List<Gym> fresh) {
        List<Gym> gyms = data.gyms().all();
        for (int i = 0; i < fresh.size(); i++) {
            int known = data.gyms().indexOf(fresh.get(i).getId());
            if (known >= 0) {
                FieldChanges.update(gyms.get(known), fresh.get(i));
                fresh.set(i, gyms.get(known));
            }
            stores.users.rememberGym(fresh.get(i));
        }
        gyms.clear();
        gyms.addAll(fresh);
    }

    private void applyWorkouts(List<Workout> merged) {
        List<Workout> workouts = data.getWorkouts();
        for (int i = 0; i < merged.size(); i++) {
            int known = data.indexOfWorkout(merged.get(i).getId());
            if (known >= 0) {
                Workout here = workouts.get(known);
                if (here != merged.get(i)) {
                    FieldChanges.update(here, merged.get(i));
                }
                merged.set(i, here);
            }
        }
        workouts.clear();
        workouts.addAll(merged);
    }
}
