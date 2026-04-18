package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

/** A draft operation retains its ID through recreation and retries. */
public final class SetLedger {
    public static boolean addOnce(Workout session, SetEntry incoming) {
        if (incoming.getId() == null) {
            throw new IllegalArgumentException("A saved set needs an operation ID");
        }
        if (session.getDeletedSetIds().contains(incoming.getId())) {
            return false;
        }
        if (incoming.getVersionId() == null) {
            incoming.setVersionId(incoming.getId() + ":initial");
        }
        for (SetEntry saved : session.getSets()) {
            if (incoming.getId().equals(saved.getId())) {
                return false;
            }
        }
        session.getSets().add(incoming);
        return true;
    }
}
