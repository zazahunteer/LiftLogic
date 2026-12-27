package com.liftlogic.app.ui;

import android.content.Intent;
import android.os.Bundle;

/**
 * Kept only so old intents, shortcuts and back stacks still resolve. The gym inventory
 * editor (equipment, plates, bar and weight steps) was retired: nothing in
 * the app requires an inventory any more (see Gym.conventional). Stored gym documents are
 * not deleted; their saved steps keep shaping load suggestions.
 *
 * Onboarding opens the main screen; any other caller goes to Plan, where exercises are chosen and replaced.
 */
public class GymEditorActivity extends BaseActivity {
    public static final String EXTRA_GYM_ID = "gym_id";
    public static final String EXTRA_ONBOARDING = "onboarding";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getIntent().getBooleanExtra(EXTRA_ONBOARDING, false)) {
            startActivity(new Intent(this, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        } else {
            startActivity(Places.of(this, "gyms"));
        }
        finish();
    }
}
