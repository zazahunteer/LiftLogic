package com.liftlogic.app.data;

import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.Pounds;

import java.util.ArrayList;
import java.util.List;

/** The saved gyms. Their editor is gone, but their own weight steps are still used. */
public final class GymStore {
    private final AppData data;
    private final List<Gym> gyms = new ArrayList<>();

    GymStore(AppData data) {
        this.data = data;
    }

    public List<Gym> all() {
        return gyms;
    }

    /** The gym the user trains in now, or null when there are no gyms. */
    public Gym active() {
        for (Gym gym : gyms) {
            if (gym.getId().equals(data.getProfile().getActiveGymId())) {
                return gym;
            }
        }
        return gyms.isEmpty() ? null : gyms.get(0);
    }

    /**
     * What sessions, suggestions and the plate helper use now that the gym editor is gone:
     * every equipment type, with the saved gym's own steps when one exists. Never null, so
     * no screen has to send the user to an inventory first. See {@link Gym#conventional}.
     */
    public Gym forTraining() {
        return conventional(active());
    }

    /** The same for another saved gym, for example the one kept in a workout. */
    public Gym conventional(Gym saved) {
        return Gym.conventional(saved, data.getProfile() != null && Pounds.chosen(data.getProfile().getUnits()));
    }

    public void save(Gym gym) {
        data.changed();
        data.users().saveGym(gym);
        int index = indexOf(gym.getId());
        if (index < 0) {
            gyms.add(gym);
        } else if (gyms.get(index) != gym) {
            gyms.set(index, gym);
        }
        if (data.getProfile().getActiveGymId() == null) {
            data.getProfile().setActiveGymId(gym.getId());
            data.saveProfile();
        }
    }

    public void delete(Gym gym) {
        data.changed();
        gyms.remove(gym);
        data.users().deleteGym(gym.getId());
        if (gym.getId().equals(data.getProfile().getActiveGymId())) {
            data.getProfile().setActiveGymId(gyms.isEmpty() ? null : gyms.get(0).getId());
            data.saveProfile();
        }
    }

    int indexOf(String gymId) {
        for (int i = 0; i < gyms.size(); i++) {
            if (gyms.get(i).getId().equals(gymId)) {
                return i;
            }
        }
        return -1;
    }
}
