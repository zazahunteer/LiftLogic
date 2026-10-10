package com.liftlogic.app.ui;

import android.content.Intent;
import android.widget.LinearLayout;

import com.liftlogic.app.R;
import com.liftlogic.app.core.readiness.ReadinessSnapshot;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.DayLog;

import java.time.LocalDate;

/** The things of every day besides training, one row each: food, how you feel and, if the user wants it, the weight. */
final class TodayRows {
    private final TodayFragment today;
    private final LinearLayout group;

    TodayRows(TodayFragment today, LinearLayout holder) {
        this.today = today;
        this.group = Rows.group(holder);
    }

    void render() {
        ReadinessSnapshot readiness = AppData.get().getReadiness();
        String score = readiness.showScore ? today.getString(R.string.rd_recovery_score, readiness.displayScore(),
                ReadinessText.title(today.requireContext(), readiness)) : null;
        String missing = score == null && checkedIn() ? missing(readiness) : null;
        group.removeAllViews();
        Rows.add(group, R.drawable.ic_cat_recovery, today.getString(R.string.gx_check_in_title), missing,
                missing != null || score != null ? score : today.getString(R.string.feel_seconds), this::openFeeling);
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
}
