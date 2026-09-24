package com.liftlogic.app.ui;

import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.data.AppData;

/** The units and the language: two choices of the account, each on its own sheet. */
final class AppSettings {

    private AppSettings() {
    }

    /** Switches the saved units of the profile. */
    static void setUnits(boolean pounds, boolean inches) {
        UserProfile profile = AppData.get().getProfile();
        if (profile == null) {
            return;
        }
        profile.setUnits(pounds ? "lb" : "KG");
        profile.setLengthUnits(inches ? "IN" : "CM");
        AppData.get().saveProfile();
    }
}
