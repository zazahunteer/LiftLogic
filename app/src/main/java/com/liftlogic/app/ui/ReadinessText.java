package com.liftlogic.app.ui;

import android.content.Context;

import com.liftlogic.app.R;
import com.liftlogic.app.core.readiness.ReadinessSnapshot;
import com.liftlogic.app.core.readiness.ReadinessSnapshot.Component;
import com.liftlogic.app.core.readiness.ReadinessSnapshot.Domain;
import com.liftlogic.app.core.readiness.ReadinessSnapshot.Reason;
import com.liftlogic.app.core.readiness.TrainingAdvisor;

/**
 * Turns a readiness snapshot into the words the screens show. The engine
 * gives only numbers and codes; every sentence the user reads is chosen here,
 * so the Today tab and the details screen always say the same thing.
 */
public final class ReadinessText {

    private ReadinessText() {
    }

    /** The headline: the category when a number is shown, else what is missing. */
    public static String title(Context context, ReadinessSnapshot snapshot) {
        if (snapshot.has(Reason.ACUTE_SYMPTOMS)) {
            return context.getString(R.string.readiness_title_symptoms);
        }
        if (!snapshot.showScore) {
            return context.getString(snapshot.coverage > 0
                    ? R.string.readiness_title_partial : R.string.readiness_title_empty);
        }
        switch (snapshot.category()) {
            case NORMAL:
                return context.getString(R.string.readiness_title_normal);
            case CHECK_LOAD:
                return context.getString(R.string.readiness_title_check);
            default:
                return context.getString(R.string.readiness_title_reduced);
        }
    }

    /** One line under the headline: what the number is based on and how complete the data is. */
    public static String basis(Context context, ReadinessSnapshot snapshot) {
        if (!snapshot.showScore) {
            return context.getString(snapshot.coverage > 0
                    ? R.string.readiness_basis_partial : R.string.readiness_basis_empty);
        }
        String source = context.getString(snapshot.usesBodySignals
                ? R.string.readiness_basis_body : R.string.readiness_basis_sleep_checkin);
        return context.getString(R.string.readiness_basis, source, coverage(context, snapshot));
    }

    public static String coverage(Context context, ReadinessSnapshot snapshot) {
        switch (snapshot.coverageLevel()) {
            case HIGH:
                return context.getString(R.string.coverage_high);
            case MEDIUM:
                return context.getString(R.string.coverage_medium);
            case LIMITED:
                return context.getString(R.string.coverage_limited);
            default:
                return context.getString(R.string.coverage_too_low);
        }
    }

    public static String domain(Context context, Domain domain) {
        switch (domain) {
            case SLEEP:
                return context.getString(R.string.factor_sleep);
            case AUTONOMIC:
                return context.getString(R.string.domain_autonomic);
            case WELLBEING:
                return context.getString(R.string.domain_wellbeing);
            default:
                return context.getString(R.string.factor_load);
        }
    }

    /** Why a part has its number, or why it has none. */
    public static String status(Context context, Component part) {
        switch (part.status) {
            case MISSING:
                return context.getString(part.domain == Domain.WELLBEING ? R.string.status_no_checkin
                        : part.domain == Domain.SLEEP ? R.string.status_no_sleep
                        : part.domain == Domain.LOAD ? R.string.status_no_rpe : R.string.status_no_body);
            case STALE:
                return context.getString(R.string.status_stale);
            case NO_BASELINE:
                return context.getString(part.domain == Domain.LOAD
                        ? R.string.status_load_baseline : R.string.status_no_baseline);
            case PRELIMINARY:
                return context.getString(R.string.status_preliminary);
            case PARTIAL:
                return context.getString(R.string.status_partial);
            default:
                return context.getString(R.string.status_ok);
        }
    }

    public static String reason(Context context, Reason reason) {
        switch (reason) {
            case SLEEP_BELOW_TARGET:
                return context.getString(R.string.reason_sleep_below);
            case SLEEP_DEBT:
                return context.getString(R.string.reason_sleep_debt);
            case HRV_BELOW_NORM:
                return context.getString(R.string.reason_hrv_low);
            case HRV_UNUSUALLY_HIGH:
                return context.getString(R.string.reason_hrv_high);
            case RHR_ABOVE_NORM:
                return context.getString(R.string.reason_rhr_high);
            case LOW_ENERGY:
                return context.getString(R.string.reason_low_energy);
            case HIGH_FATIGUE:
                return context.getString(R.string.reason_high_fatigue);
            case HIGH_STRESS:
                return context.getString(R.string.reason_high_stress);
            case LOAD_ABOVE_BASELINE:
                return context.getString(R.string.reason_load_high);
            case SIGNALS_DISAGREE:
                return context.getString(R.string.reason_disagree);
            case COMBINED_WARNING:
                return context.getString(R.string.reason_combined);
            case MUSCLE_SORENESS:
                return context.getString(R.string.reason_soreness);
            case PAIN:
                return context.getString(R.string.reason_pain);
            case ILLNESS:
                return context.getString(R.string.reason_illness);
            default:
                return context.getString(R.string.reason_acute);
        }
    }

    /** What is still missing for a score, one line per step. */
    public static String gaps(Context context, ReadinessSnapshot snapshot) {
        StringBuilder text = new StringBuilder();
        for (ReadinessSnapshot.Gap gap : snapshot.gaps) {
            String line = gap == ReadinessSnapshot.Gap.CHECK_IN ? context.getString(R.string.gap_check_in)
                    : gap == ReadinessSnapshot.Gap.SLEEP ? context.getString(R.string.gap_sleep)
                    : gap == ReadinessSnapshot.Gap.RATE_WORKOUT ? context.getString(R.string.gap_rate)
                    : context.getResources().getQuantityString(R.plurals.gap_days, snapshot.loadDaysLeft,
                            snapshot.loadDaysLeft);
            text.append(text.length() == 0 ? "" : "\n").append("• ").append(line);
        }
        return text.toString();
    }

    /** The suggestion for today's workout in one or two sentences. */
    public static String advice(Context context, TrainingAdvisor.Level level) {
        switch (level) {
            case SEEK_HELP:
                return context.getString(R.string.advice_seek_help);
            case AVOID_PAIN:
                return context.getString(R.string.advice_avoid_pain);
            case SKIP_HEAVY:
                return context.getString(R.string.advice_skip_heavy);
            case LIGHT_OR_MOVE:
                return context.getString(R.string.advice_light_or_move);
            case REDUCE_VOLUME:
                return context.getString(R.string.advice_reduce);
            case WARM_UP_AND_SEE:
                return context.getString(R.string.advice_warm_up);
            case NEED_CHECK_IN:
                return context.getString(R.string.advice_need_check_in);
            default:
                return context.getString(R.string.advice_plan);
        }
    }
}
