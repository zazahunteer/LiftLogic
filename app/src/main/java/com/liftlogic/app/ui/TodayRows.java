package com.liftlogic.app.ui;

import android.content.Intent;
import android.widget.LinearLayout;

import com.liftlogic.app.R;
import com.liftlogic.app.core.body.BodyLedger;
import com.liftlogic.app.core.body.Measurement;
import com.liftlogic.app.core.nutrition.NutritionDay;
import com.liftlogic.app.core.nutrition.NutritionTargets;
import com.liftlogic.app.core.readiness.ReadinessSnapshot;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.DayLog;
import com.liftlogic.app.data.body.BodyRepository;

import java.time.LocalDate;

/** The things of every day besides training, one row each: food, how you feel and, if the user wants it, the weight. */
final class TodayRows {
    private final TodayFragment today;
    private final LinearLayout group;
    /** What the rows say now. They are drawn again only when it changes, so TalkBack keeps its place. */
    private String shown = "";

    TodayRows(TodayFragment today, LinearLayout holder) {
        this.today = today;
        this.group = Rows.group(holder);
    }

    void render() {
        String food = food();
        ReadinessSnapshot readiness = AppData.get().getReadiness();
        String score = readiness.showScore ? today.getString(R.string.rd_recovery_score, readiness.displayScore(),
                ReadinessText.title(today.requireContext(), readiness)) : null;
        String missing = score == null && checkedIn() ? missing(readiness) : null;
        BodyRepository body = BodyRepository.get(today.requireContext());
        boolean showsWeight = body != null && body.weightOnToday();
        String weight = showsWeight ? weight(body) : null;
        String next = food + "\n" + score + missing + "\n" + showsWeight + weight;
        if (next.equals(shown)) {
            return;
        }
        shown = next;
        group.removeAllViews();
        Rows.add(group, R.drawable.ic_cat_nutrition, today.getString(R.string.food), null, food,
                () -> today.startActivity(new Intent(today.requireContext(), NutritionActivity.class)));
        Rows.add(group, R.drawable.ic_cat_recovery, today.getString(R.string.gx_check_in_title), missing,
                missing != null || score != null ? score : today.getString(R.string.feel_seconds), this::openFeeling);
        if (showsWeight) {
            Rows.add(group, R.drawable.ic_add, today.getString(R.string.gx_body_weight), null, weight,
                    () -> MeasurementSheet.open((BaseActivity) today.requireActivity(), this::render));
        }
    }

    private String food() {
        AppData data = AppData.get();
        LocalDate date = LocalDate.now();
        NutritionDay day = data.days().nutritionOf(date.toEpochDay());
        if (day == null || !day.hasAnything()) {
            return today.getString(R.string.gx_not_logged);
        }
        if (day.getKcal() == null) {
            return today.getString(R.string.rd_food_no_energy);
        }
        NutritionTargets.Result targets = NutritionTargets.compute(data.getProfile(), date.getYear(),
                System.currentTimeMillis());
        String eaten = ProgressText.whole(day.getKcal());
        return targets.kcal == null ? today.getString(R.string.rd_kcal, eaten)
                : today.getString(R.string.rd_kcal_of, eaten, ProgressText.whole(targets.kcal));
    }

    private static boolean checkedIn() {
        DayLog log = AppData.get().days().of(LocalDate.now().toEpochDay());
        return log != null && log.getCheckIn() != null;
    }

    private void openFeeling() {
        // Without an answer and without data of a watch there is nothing to show yet, so the questions come first.
        today.startActivity(!checkedIn() && !AppData.get().getReadiness().showScore
                ? CheckInActivity.intent(today.requireContext())
                : new Intent(today.requireContext(), ReadinessActivity.class));
    }

    /** Answered, but no score yet: says what is really missing. */
    private String missing(ReadinessSnapshot snapshot) {
        if (snapshot.gaps.contains(ReadinessSnapshot.Gap.SLEEP)) {
            return today.getString(R.string.gap_today_sleep);
        }
        if (snapshot.gaps.contains(ReadinessSnapshot.Gap.RATE_WORKOUT)) {
            return today.getString(R.string.gap_today_rate);
        }
        if (snapshot.gaps.contains(ReadinessSnapshot.Gap.LOAD_DAYS)) {
            return Formats.count(today.requireContext(), R.plurals.gap_today_days, snapshot.loadDaysLeft);
        }
        return today.getString(R.string.rd_recovery_manual);
    }

    private String weight(BodyRepository body) {
        Measurement latest = BodyLedger.latest(body.all(), "WEIGHT");
        return latest == null ? today.getString(R.string.gx_not_logged)
                : BodyText.value(today.requireContext(), latest.metric, latest.value) + " · "
                        + BodyText.when(today.requireContext(), latest);
    }
}
