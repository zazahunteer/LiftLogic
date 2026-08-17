package com.liftlogic.app.ui;

import com.liftlogic.app.data.AppData;

/** A page that changes the profile in place. While it is open, a sync does not replace what is edited. */
abstract class ProfilePage extends PageActivity {
    @Override
    protected void onStart() {
        super.onStart();
        AppData.get().beginEditing();
    }

    @Override
    protected void onStop() {
        AppData.get().endEditing();
        super.onStop();
    }
}
