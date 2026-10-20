package com.liftlogic.app.ui;

import com.liftlogic.app.R;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.data.AppData;

import java.util.List;

/**
 * "Add to calendar": opens the calendar app with one repeating event on the training days. The user looks at it and
 * saves it there. LiftLogic asks for no calendar permission and can not see or change the calendar.
 */
final class CalendarEvent {

    private CalendarEvent() {
    }

    static void open(BaseActivity activity) {
        UserProfile profile = AppData.get().getProfile();
        List<Integer> days = profile.getTrainingDays();
        if (days == null || days.isEmpty()) {
            activity.showMessage(R.string.calendar_no_days);
            return;
        }
    }
}
