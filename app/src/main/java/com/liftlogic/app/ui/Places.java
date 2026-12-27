package com.liftlogic.app.ui;

import android.content.Context;
import android.content.Intent;

import androidx.annotation.IdRes;

import com.liftlogic.app.R;

/**
 * Where every function lives now. The names are the pages of the former settings hub: a link that still
 * uses an old name opens the new home of that function, never an empty screen.
 */
final class Places {

    private Places() {
    }

    /** The home of a page. A name nobody knows opens the account, where the old settings are. */
    static Intent of(Context context, String page) {
        switch (page) {
            case "personal":
                return PersonalDetailsActivity.intent(context, false);
            case "targets":
                return new Intent(context, FoodTargetsActivity.class);
            case "review":
                return new Intent(context, WeekReviewActivity.class);
            case "insights":
                return new Intent(context, TipsActivity.class);
            case "group":
                return new Intent(context, FriendsActivity.class);
            case "program":
            case "advancedProgram":
                return PlanSettingsActivity.intent(context);
            case "day":
            case "prescription":
                // The caller adds the day and the line.
                return new Intent(context, PlanDayActivity.class);
            case "liftGoals":
                return ChosenExercisesActivity.focus(context);
            case "exclusions":
                return ChosenExercisesActivity.never(context);
            case "block":
                return new Intent(context, TrainingBlockActivity.class);
            case "connections":
                return new Intent(context, ConnectionsActivity.class);
            case "signin":
                return new Intent(context, SignInMethodsActivity.class);
            case "records":
                return RecordsActivity.intent(context);
            case "gyms":
                // The equipment list is retired. Its documents stay and still supply their steps to suggestions.
                return tab(context, R.id.nav_plan);
            default:
                return new Intent(context, AccountActivity.class);
        }
    }

    /** A tab of the main screen, on top of whatever is open. */
    static Intent tab(Context context, @IdRes int tab) {
        return new Intent(context, MainActivity.class).putExtra(MainActivity.EXTRA_TAB, tab)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
    }
}
