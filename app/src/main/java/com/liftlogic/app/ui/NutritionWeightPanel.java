package com.liftlogic.app.ui;

import android.widget.LinearLayout;

import com.liftlogic.app.R;
import com.liftlogic.app.core.body.BodyLedger;
import com.liftlogic.app.core.body.BodyMetric;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.nutrition.NutritionDay;
import com.liftlogic.app.core.nutrition.NutritionTargets;
import com.liftlogic.app.core.nutrition.WeightTrend;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.body.BodyRepository;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Body weight on the nutrition screen: today, the trend and a careful offer to correct the calories. */
final class NutritionWeightPanel {
    private static final int DAYS_BETWEEN_CORRECTIONS = 14;
    private static final long DAY_MILLIS = 24L * 3600_000;

    private final BaseActivity activity;
    private final Runnable changed;

    NutritionWeightPanel(BaseActivity activity, Runnable changed) {
        this.activity = activity;
        this.changed = changed;
    }

    /** Today's weight and where it goes, for More. */
    void show(LinearLayout content) {
        long today = LocalDate.now().toEpochDay();
        Double weighed = null;
        for (BodyLedger.DayValue value : daily()) {
            weighed = value.day == today ? Double.valueOf(value.value) : weighed;
        }
        WeightTrend.Result trend = trend(today);
        Rows.section(content, activity.getString(R.string.gx_body_weight));
        LinearLayout group = Rows.group(content);
        Rows.add(group, 0, activity.getString(R.string.weight_today), null,
                weighed == null ? activity.getString(R.string.weight_add)
                        : BodyText.value(activity, BodyMetric.WEIGHT, weighed),
                () -> MeasurementSheet.open(activity, changed));
        boolean unknown = trend.kgPerWeek == null;
        Rows.add(group, 0, activity.getString(R.string.weight_trend),
                unknown ? activity.getString(R.string.weight_trend_need, WeightTrend.MIN_WEIGH_INS,
                        WeightTrend.MIN_SPAN_DAYS, trend.weighIns) : verdictText(trend, completeFoodDays(today)),
                unknown ? activity.getString(R.string.no_value) : BodyText.weightPerWeek(activity, trend.kgPerWeek),
                null);
    }

    private List<BodyLedger.DayValue> daily() {
        BodyRepository body = BodyRepository.get(activity);
        return body == null ? new ArrayList<>() : body.daily("WEIGHT");
    }

    /** One value per day, so several weigh-ins on one morning are one point of the trend. */
    private WeightTrend.Result trend(long today) {
        List<WeightTrend.Point> points = new ArrayList<>();
        for (BodyLedger.DayValue value : daily()) {
            points.add(new WeightTrend.Point(value.day, value.value));
        }
        return WeightTrend.analyze(points, today, completeFoodDays(today), AppData.get().getProfile().getNutritionGoal());
    }

    private static int completeFoodDays(long today) {
        int complete = 0;
        for (long day = today - WeightTrend.PERIOD_DAYS + 1; day <= today; day++) {
            NutritionDay food = AppData.get().days().nutritionOf(day);
            if (food != null && food.isComplete()) {
                complete++;
            }
        }
        return complete;
    }

    /** Offered only as a question, never in gentle mode, and not right after a change. */
    void offer(LinearLayout content, NutritionTargets.Result targets) {
        WeightTrend.Result trend = trend(LocalDate.now().toEpochDay());
        UserProfile profile = AppData.get().getProfile();
        boolean gentle = targets.has(NutritionTargets.Limit.GENTLE_MODE) || targets.has(NutritionTargets.Limit.UNDER_18);
        boolean recentChange = System.currentTimeMillis() - profile.getNutritionTargetsChangedAt()
                < DAYS_BETWEEN_CORRECTIONS * DAY_MILLIS;
        if (trend.kcalChange == 0 || targets.kcal == null || gentle || recentChange) {
            return;
        }
        int newTarget = targets.kcal + trend.kcalChange;
        content.addView(PageUi.action(activity, activity.getString(R.string.weight_apply, newTarget), false, () -> {
            profile.setManualKcal(newTarget);
            profile.setNutritionTargetsChangedAt(System.currentTimeMillis());
            AppData.get().saveProfile();
            changed.run();
        }));
    }

    private String verdictText(WeightTrend.Result trend, int completeFoodDays) {
        switch (trend.verdict) {
            case ON_TRACK:
                return activity.getString(R.string.weight_on_track);
            case SUGGEST_LESS:
                return activity.getString(R.string.weight_suggest_less, WeightTrend.KCAL_STEP);
            case SUGGEST_MORE:
                return activity.getString(R.string.weight_suggest_more, WeightTrend.KCAL_STEP);
            default:
                return activity.getString(R.string.weight_need_food_days, WeightTrend.MIN_COMPLETE_FOOD_DAYS, completeFoodDays);
        }
    }
}
