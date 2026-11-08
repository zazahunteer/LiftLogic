package com.liftlogic.app.ui;

import android.widget.LinearLayout;

import com.liftlogic.app.R;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.nutrition.NutritionDay;
import com.liftlogic.app.core.nutrition.NutritionScore;
import com.liftlogic.app.core.nutrition.NutritionTargets;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.DayLog;

import java.util.ArrayList;
import java.util.List;

/** "More" under the food of a day: whether the day is complete and where its numbers come from. */
final class FoodMore {
    private final BaseActivity screen;
    private final long epochDay;
    private final Runnable changed;

    FoodMore(BaseActivity screen, long epochDay, Runnable changed) {
        this.screen = screen;
        this.epochDay = epochDay;
        this.changed = changed;
    }

    void addTo(LinearLayout page, NutritionDay day, NutritionTargets.Result targets) {
        completion(page, day, targets, AppData.get().getProfile());
        source(page, day, AppData.get().getProfile());
    }

    /** Where the numbers of this day come from, and the way to type them or to go back to the imported ones. */
    private void source(LinearLayout content, NutritionDay day, UserProfile profile) {
        Rows.section(content, screen.getString(R.string.gx_source_title));
        String name = NutritionText.source(screen, profile.getNutritionSource());
        LinearLayout group = Rows.group(content);
        Rows.add(group, 0, Formats.heading(name), screen.getString(R.string.food_source_change), null, () -> screen.startActivity(
                SourceActivity.of(screen, "food")));
        if (profile.getNutritionSource() == null) {
            return;
        }
        if (day != null && day.isOverride()) {
            // The user's own totals stand for this day; the imported total is kept aside, never added.
            Rows.add(group, 0, screen.getString(R.string.bx_food_use_imported),
                    screen.getString(R.string.bx_food_override_badge), null, this::useImported);
            return;
        }
        content.addView(PageUi.text(screen, day == null ? screen.getString(R.string.gx_imported_missing, name)
                : day.getUpdatedAt() > 0 ? screen.getString(R.string.gx_source_updated, name,
                Formats.dateTime(day.getUpdatedAt())) : screen.getString(R.string.gx_source_line, name),
                R.style.Text_Secondary));
        if (AppData.get().health().isFailed() && AppData.get().health().getResult() != null) {
            content.addView(PageUi.text(screen, screen.getString(R.string.bx_food_cached,
                    Formats.dateTime(AppData.get().health().getResult().readAtMillis)), R.style.Text_Caption));
        }
    }

    /** Completion is an explicit statement with a deliberate reopen, never a side effect of saving. */
    private void completion(LinearLayout content, NutritionDay day, NutritionTargets.Result targets, UserProfile profile) {
        Rows.section(content, screen.getString(R.string.gx_completion));
        boolean any = day != null && day.hasAnything();
        boolean complete = any && day.isComplete();
        String status;
        if (complete) {
            Integer alignment = profile.isNutritionScoreEnabled() && !targets.has(NutritionTargets.Limit.GENTLE_MODE)
                    && !targets.has(NutritionTargets.Limit.UNDER_18) ? NutritionScore.alignment(day, targets) : null;
            status = alignment == null ? screen.getString(R.string.gx_day_complete)
                    : screen.getString(R.string.gx_day_complete_score, alignment);
        } else {
            status = screen.getString(any ? R.string.gx_day_open : R.string.gx_complete_needs_data);
        }
        content.addView(PageUi.text(screen, status, R.style.Text_Body));
        if (any && !complete) {
            // Partial stays partial until the user says otherwise; low numbers never prove it.
            content.addView(PageUi.text(screen, screen.getString(R.string.bx_food_partial, fieldsPresent(day)),
                    R.style.Text_Caption));
        }
        if (any) {
            content.addView(
                    PageUi.action(screen, screen.getString(complete ? R.string.gx_reopen_day : R.string.gx_mark_complete),
                            false, () -> setComplete(!complete)));
        }
    }

    /** "Use imported total": the override of this day ends; the day's completion stays. */
    private void useImported() {
        DayLog log = AppData.get().days().ofOrNew(epochDay);
        NutritionDay day = log.getNutrition();
        if (day == null) {
            return;
        }
        day.setOverride(false);
        day.setKcal(null);
        day.setProteinG(null);
        day.setCarbsG(null);
        day.setFatG(null);
        day.setUpdatedAt(System.currentTimeMillis());
        AppData.get().days().save(log);
        changed.run();
        screen.showFeedback(Feedback.Kind.SAVED, screen.getString(R.string.bx_food_using_imported), 0, null);
    }

    /** "energy, protein", or "none": which numbers this day really carries. */
    private String fieldsPresent(NutritionDay day) {
        List<String> names = new ArrayList<>();
        if (day.getKcal() != null) {
            names.add(screen.getString(R.string.bx_field_kcal));
        }
        if (day.getProteinG() != null) {
            names.add(screen.getString(R.string.bx_field_protein));
        }
        if (day.getCarbsG() != null) {
            names.add(screen.getString(R.string.bx_field_carbs));
        }
        if (day.getFatG() != null) {
            names.add(screen.getString(R.string.bx_field_fat));
        }
        return names.isEmpty() ? screen.getString(R.string.bx_fields_none) : String.join(", ", names);
    }

    private void setComplete(boolean complete) {
        DayLog log = AppData.get().days().ofOrNew(epochDay);
        NutritionDay day = log.getNutrition();
        if (day == null) {
            // An imported day keeps its completion in the day document, like before.
            day = new NutritionDay();
            day.setSource(NutritionDay.SOURCE_MANUAL);
            log.setNutrition(day);
        }
        day.setComplete(complete);
        day.setUpdatedAt(System.currentTimeMillis());
        AppData.get().days().save(log);
        changed.run();
        screen.showFeedback(Feedback.Kind.SAVED,
                screen.getString(complete ? R.string.gx_day_marked_complete : R.string.gx_day_reopened), 0, null);
    }
}
