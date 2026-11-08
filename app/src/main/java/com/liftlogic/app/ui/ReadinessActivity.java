package com.liftlogic.app.ui;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.view.ViewCompat;

import com.liftlogic.app.R;
import com.liftlogic.app.core.model.BodyArea;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.core.readiness.CheckIn;
import com.liftlogic.app.core.readiness.DayMetrics;
import com.liftlogic.app.core.readiness.ReadinessConfig;
import com.liftlogic.app.core.readiness.ReadinessSnapshot.Component;
import com.liftlogic.app.core.readiness.ReadinessSnapshot.Reason;
import com.liftlogic.app.core.readiness.ReadinessSnapshot;
import com.liftlogic.app.core.readiness.TrainingAdvisor;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.DayLog;
import com.liftlogic.app.data.health.ReadinessLoader;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Recovery, the overview behind Today's Recovery entry.
 * <p>
 * Order: date, then an urgent-help notice that interrupts everything else when acute
 * symptoms were reported, then one focus (the existing score with its scale, or Check in
 * when it isn't available), persistent illness / pain notices, the existing advice, today's
 * answers in plain rows and the way it is calculated. No new score or rule was introduced:
 * the number, the reasons and the advice come from ReadinessEngine and TrainingAdvisor as
 * before. Self-reports, derived messages and device measurements are named as such.
 */
public class ReadinessActivity extends BaseActivity {
    private LinearLayout content;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!requireData()) {
            return;
        }
        setContentView(R.layout.activity_page);
        findViewById(R.id.pageRoot).setBackgroundResource(R.drawable.bg_canvas);
        setUpToolbar(R.string.gx_recovery, true);
        SystemBars.padBottom(findViewById(R.id.pageScroll));
        content = findViewById(R.id.pageContent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (content != null && AppData.get().isLoaded()) {
            ReadinessLoader.compute(AppData.get(), System.currentTimeMillis());
            render();
        }
    }

    private void render() {
        content.removeAllViews();
        ReadinessSnapshot snapshot = AppData.get().getReadiness();
        long today = LocalDate.now().toEpochDay();
        DayLog log = AppData.get().days().of(today);
        CheckIn checkIn = log == null ? null : log.getCheckIn();

        content.addView(
                PageUi.text(this, getString(R.string.gx_today_date, Formats.day(today)), R.style.Text_Secondary));

        // An emergency interrupts routine readiness messaging: nothing about training comes first.
        boolean urgent = snapshot.has(Reason.ACUTE_SYMPTOMS);
        if (urgent) {
            content.addView(HealthNotices.urgent(this));
        } else {
            renderFocus(snapshot, checkIn);
            if (snapshot.has(Reason.ILLNESS)) {
                content.addView(HealthNotices.warning(this, getString(R.string.gx_ill_title),
                        getString(R.string.advice_skip_heavy)));
            }
            if (snapshot.has(Reason.PAIN)) {
                content.addView(HealthNotices.warning(this, getString(R.string.gx_pain_title),
                        getString(R.string.gx_pain_body) + "\n\n"
                                + PainText.advice(this, snapshot, AppData.get().exercisesOfToday())));
            }
        }

        Rows.add(Rows.group(content), 0, getString(R.string.gx_sleep), null, sleepText(log), null);

        if (checkIn == null && lastCheckInDay() != null) {
            content.addView(PageUi.text(this, getString(R.string.gx_last_check_in_old, lastCheckInDay()),
                    R.style.Text_Caption));
        }
        LinearLayout actions = PageUi.column(this);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = PageUi.dp(this, 16);
        content.addView(actions, params);
        actions.addView(
                PageUi.action(this, getString(checkIn == null ? R.string.gx_check_in : R.string.gx_edit_check_in),
                        checkIn == null && !urgent, () -> startActivity(CheckInActivity.intent(this))));
        if (checkIn != null) {
            LinearLayout details = PageUi.column(this);
            renderInputs(details, checkIn);
            ExerciseContent.addDisclosure(content, getString(R.string.gx_recorded_inputs), details);
        }
        if (!urgent && snapshot.showScore) {
            actions.addView(PageUi.action(this, getString(R.string.gx_how_calculated), false, () -> explain(snapshot)));
        }
        actions.addView(PageUi.action(this, getString(R.string.gx_manage_health_source), false, () ->
                startActivity(SourceActivity.of(this, "watch"))));
        content.addView(PageUi.text(this, getString(R.string.gx_self_report_note), R.style.Text_Caption));
    }

    /** The existing score with its scale, or a plain Check in when there isn't a reliable one. */
    private void renderFocus(ReadinessSnapshot snapshot, CheckIn checkIn) {
        LinearLayout hero = PageUi.column(this);
        hero.setPadding(0, PageUi.dp(this, 16), 0, PageUi.dp(this, 4));
        content.addView(hero);
        if (snapshot.showScore) {
            LinearLayout line = new LinearLayout(this);
            line.setGravity(Gravity.BOTTOM);
            TextView number = new TextView(this);
            number.setTextAppearance(R.style.Text_Hero);
            PageUi.fitLineHeight(number);
            number.setText(String.valueOf(snapshot.displayScore()));
            TextView scale = new TextView(this);
            scale.setTextAppearance(R.style.Text_HeroUnit);
            scale.setText(R.string.gx_score_of);
            scale.setPaddingRelative(PageUi.dp(this, 8), 0, 0, PageUi.dp(this, 9));
            line.addView(number);
            line.addView(scale);
            line.setContentDescription(snapshot.displayScore() + " " + getString(R.string.gx_score_of));
            line.setFocusable(true);
            hero.addView(line);
            TextView title = PageUi.text(this, ReadinessText.title(this, snapshot), R.style.Text_Feature);
            ViewCompat.setAccessibilityHeading(title, true);
            hero.addView(title);
            hero.addView(PageUi.text(this, ReadinessText.basis(this, snapshot), R.style.Text_Secondary));
            hero.addView(PageUi.text(this, ReadinessText.advice(this, new TrainingAdvisor().suggest(snapshot)),
                    R.style.Text_Body));
        } else {
            TextView title = PageUi.text(this, getString(checkIn == null ? R.string.gx_no_check_in_today
                    : R.string.gap_title), R.style.Text_Feature);
            ViewCompat.setAccessibilityHeading(title, true);
            hero.addView(title);
            if (checkIn == null) {
                hero.addView(PageUi.text(this, getString(R.string.gx_no_check_in_body), R.style.Text_Secondary));
            }
            hero.addView(PageUi.text(this, ReadinessText.gaps(this, snapshot), R.style.Text_Body));
            Workout unrated = snapshot.unratedRecently ? lastUnratedWorkout() : null;
            if (unrated != null) {
                hero.addView(PageUi.action(this, getString(R.string.gap_rate_action), false, () ->
                        EffortScale.edit(this, unrated, () -> {
                            ReadinessLoader.compute(AppData.get(), System.currentTimeMillis());
                            render();
                        })));
            }
        }
    }

    private static Workout lastUnratedWorkout() {
        for (Workout workout : AppData.get().finishedWorkouts()) {
            if (workout.getSessionRpe() < 0) {
                return workout;
            }
        }
        return null;
    }

    /** Today's answers in readable rows; an old check-in is named as old, not shown as today's. */
    private void renderInputs(LinearLayout details, CheckIn checkIn) {
        details.addView(PageUi.text(this, getString(R.string.gx_checked_in_at,
                Formats.dateTime(checkIn.getTimeMillis())), R.style.Text_Caption));
        LinearLayout group = Rows.group(details);
        Rows.add(group, 0, getString(R.string.gx_energy), null, scaleText(checkIn == null ? 0 : checkIn.getEnergy()),
                null);
        Rows.add(group, 0, getString(R.string.gx_fatigue), null, scaleText(checkIn == null ? 0 : checkIn.getFatigue()),
                null);
        Rows.add(group, 0, getString(R.string.gx_stress), null, scaleText(checkIn == null ? 0 : checkIn.getStress()),
                null);
        Rows.add(group, 0, getString(R.string.gx_soreness), null, soreText(checkIn), null);
        if (checkIn != null) {
            List<BodyArea> areas = BodyArea.fromNames(checkIn.getPainAreas());
            Rows.add(group, 0, getString(R.string.check_in_pain), areas.isEmpty() ? null : PainText.areas(this, areas),
                    check(checkIn.answer(CheckIn.CHECK_PAIN, checkIn.isPain())), null);
            Rows.add(group, 0, getString(R.string.check_in_ill), null,
                    check(checkIn.answer(CheckIn.CHECK_ILL, checkIn.isIll())), null);
            Rows.add(group, 0, getString(R.string.check_in_acute), null,
                    check(checkIn.answer(CheckIn.CHECK_ACUTE, checkIn.isAcuteSymptoms())), null);
        }
    }

    private String lastCheckInDay() {
        long newest = -1;
        for (DayLog day : AppData.get().days().all().values()) {
            if (day.getCheckIn() != null && day.getEpochDay() > newest) {
                newest = day.getEpochDay();
            }
        }
        return newest < 0 ? null : ProgressText.dayWithYear(newest);
    }

    private String scaleText(int value) {
        if (!CheckIn.valid(value)) {
            return getString(R.string.gx_not_answered);
        }
        int[] words = {R.string.gx_scale_word_1, R.string.gx_scale_word_2, R.string.gx_scale_word_3,
                R.string.gx_scale_word_4, R.string.gx_scale_word_5};
        return getString(R.string.gx_scale_value, value, getString(words[value - 1]));
    }

    private String sleepText(DayLog log) {
        long today = LocalDate.now().toEpochDay();
        for (DayMetrics day : AppData.get().health().getDays()) {
            if (day.epochDay == today && day.hasValidSleep() && day.sleepSourceQuality >= ReadinessConfig.SOURCE_DEVICE
                    && day.sleepMinutes != null) {
                return getString(R.string.gx_sleep_device, AppLanguage.number("0.0", day.sleepMinutes / 60.0));
            }
        }
        if (log != null && log.getManualSleepMinutes() != null) {
            int minutes = log.getManualSleepMinutes();
            return getString(R.string.gx_sleep_self, getString(R.string.gx_sleep_value, minutes / 60, minutes % 60));
        }
        return getString(R.string.gx_not_recorded);
    }

    private String soreText(CheckIn checkIn) {
        if (checkIn == null) {
            return getString(R.string.gx_not_answered);
        }
        if (checkIn.getSoreMuscles().isEmpty()) {
            return getString(checkIn.getAnsweredChecks().contains(CheckIn.CHECK_SORENESS)
                    ? R.string.gx_none_reported : R.string.gx_not_answered);
        }
        List<String> names = new ArrayList<>();
        for (String name : checkIn.getSoreMuscles()) {
            MuscleGroup muscle = MuscleGroup.fromName(name);
            names.add(muscle == null ? name : Labels.of(this, muscle));
        }
        return TextUtils.join(", ", names);
    }

    private String check(Boolean answer) {
        return getString(
                answer == null ? R.string.gx_not_answered : answer ? R.string.gx_answer_yes : R.string.gx_answer_no);
    }

    /** The existing parts, weights and measurements, in a sheet. */
    private void explain(ReadinessSnapshot snapshot) {
        LinearLayout sheet = PageUi.column(this);
        int margin = getResources().getDimensionPixelSize(R.dimen.screen_margin);
        sheet.setPadding(margin, 0, margin, PageUi.dp(this, 24));
        sheet.addView(PageUi.text(this, getString(R.string.gx_how_calculated), R.style.Text_Feature));
        sheet.addView(PageUi.text(this, getString(R.string.gx_how_calculated_intro), R.style.Text_Secondary));
        sheet.addView(PageUi.text(this, getString(R.string.readiness_as_of, Formats.dateTime(snapshot.asOfMillis),
                snapshot.algorithm), R.style.Text_Caption));
        Rows.section(sheet, getString(R.string.gx_score_parts));
        LinearLayout parts = Rows.group(sheet);
        for (Component part : snapshot.components) {
            String value = part.score == null ? getString(R.string.no_value) : String.valueOf(Math.round(part.score));
            String line = ReadinessText.status(this, part);
            if (part.score != null) {
                line += " · " + getString(R.string.data_quality, Math.round(part.quality * 100));
            }
            Rows.add(parts, 0, ReadinessText.domain(this, part.domain) + " · "
                    + getString(R.string.weight_percent, Math.round(part.weight * 100)), line, value, null);
        }
        StringBuilder why = new StringBuilder();
        for (Reason reason : snapshot.reasons) {
            why.append(why.length() > 0 ? "\n" : "").append("• ").append(ReadinessText.reason(this, reason));
        }
        if (snapshot.preliminary) {
            why.append(why.length() > 0 ? "\n" : "").append("• ").append(getString(R.string.reason_preliminary));
        }
        if (why.length() > 0) {
            sheet.addView(PageUi.text(this, why.toString(), R.style.Text_Body));
        }
        Rows.section(sheet, getString(R.string.gx_measurements));
        LinearLayout details = Rows.group(sheet);
        Rows.add(details, 0, getString(R.string.detail_last_night),
                getString(R.string.detail_sleep_target, hours(snapshot.sleepTargetHours)),
                snapshot.lastNightHours == null ? getString(R.string.no_value)
                        : getString(R.string.hours_value, hours(snapshot.lastNightHours)), null);
        Rows.add(details, 0, getString(R.string.detail_hrv), getString(R.string.detail_baseline_days,
                snapshot.hrvBaselineDays, ReadinessConfig.BASELINE_MIN_DAYS), deviation(snapshot.hrvZ), null);
        Rows.add(details, 0, getString(R.string.detail_rhr), getString(R.string.detail_baseline_days,
                        snapshot.restingHrBaselineDays, ReadinessConfig.BASELINE_MIN_DAYS), deviation(snapshot.restingHrZ),
                null);
        Rows.add(details, 0, getString(R.string.detail_load), getString(R.string.detail_load_days,
                        snapshot.loadBaselineDays, ReadinessConfig.LOAD_BASELINE_MIN_DAYS),
                snapshot.loadNow == null ? getString(R.string.no_value) : String.valueOf(Math.round(snapshot.loadNow)),
                null);
        Rows.add(details, 0, getString(R.string.detail_coverage), getString(R.string.detail_coverage_hint),
                getString(R.string.percent_value, Math.round(snapshot.coverage * 100)), null);
        Sheets.show(this, sheet, null);
    }

    private String deviation(Double z) {
        return z == null ? getString(R.string.no_value) : AppLanguage.leftToRight(AppLanguage.number("+0.0 σ;-0.0 σ", z));
    }

    private static String hours(Double hours) {
        return hours == null ? "" : AppLanguage.number("0.0", hours);
    }
}
