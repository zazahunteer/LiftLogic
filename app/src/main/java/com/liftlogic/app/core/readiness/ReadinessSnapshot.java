package com.liftlogic.app.core.readiness;

import com.liftlogic.app.core.model.BodyArea;

import java.util.ArrayList;
import java.util.List;

/**
 * The answer of {@link ReadinessEngine} for one moment: the score (or no
 * score), how complete the data was, each part with its own number, and the
 * reasons in words the screen can show.
 *
 * Three different things are kept apart on purpose:
 * 1. the readiness score itself,
 * 2. limits of today's session (pain, soreness, symptoms),
 * 3. how complete and reliable the data was (coverage).
 */
public class ReadinessSnapshot {

    public enum Domain { SLEEP, AUTONOMIC, WELLBEING, LOAD }

    /** Why a part of the score is present, weaker, or missing. */
    public enum Status { OK, MISSING, STALE, NO_BASELINE, PRELIMINARY, PARTIAL }

    public enum Category { NORMAL, CHECK_LOAD, REDUCED }

    public enum Coverage { TOO_LOW, LIMITED, MEDIUM, HIGH }

    /** Short machine-readable reasons. The screen turns each one into a sentence. */
    public enum Gap {
        CHECK_IN, SLEEP, RATE_WORKOUT, LOAD_DAYS
    }

    public enum Reason {
        SLEEP_BELOW_TARGET, SLEEP_DEBT, HRV_BELOW_NORM, HRV_UNUSUALLY_HIGH, RHR_ABOVE_NORM,
        LOW_ENERGY, HIGH_FATIGUE, HIGH_STRESS, LOAD_ABOVE_BASELINE,
        SIGNALS_DISAGREE, COMBINED_WARNING, MUSCLE_SORENESS, PAIN, ILLNESS, ACUTE_SYMPTOMS
    }

    /** One of the four parts of the score. */
    public static final class Component {
        public final Domain domain;
        /** 0 to 100, or null when this part has no usable data. */
        public final Double score;
        /** 0 to 1: how usable the data of this part was. Not a probability. */
        public final double quality;
        public final double weight;
        public final Status status;

        public Component(Domain domain, Double score, double quality, double weight, Status status) {
            this.domain = domain;
            this.score = score;
            this.quality = quality;
            this.weight = weight;
            this.status = status;
        }
    }

    public String algorithm = ReadinessConfig.VERSION;
    public long asOfMillis;
    /** The exact score before rounding, or null when there is nothing to count. */
    public Double rawScore;
    /** True when the rules allow showing the number. */
    public boolean showScore;
    /** C: the share of the full picture that was available, 0 to 1. */
    public double coverage;
    public final List<Component> components = new ArrayList<>();
    public final List<Reason> reasons = new ArrayList<>();
    /** Why there is no score yet, the easiest step first. Empty when the score is shown. */
    public final List<Gap> gaps = new ArrayList<>();
    /** A longer workout of the last three days has no answer to "how hard was it". */
    public boolean unratedRecently;
    /** Days with a known training load that are still needed for the load part. */
    public int loadDaysLeft;
    /** Where it hurts, when the user reported pain and named the place. */
    public final List<BodyArea> painAreas = new ArrayList<>();

    // Details for the "why" screen. Null means "not available".
    public Double lastNightHours;
    public int previousNights;
    public Double sleepTargetHours;
    public Double hrvZ;
    public Double hrvScore;
    public int hrvBaselineDays;
    public Double restingHrZ;
    public Double restingHrScore;
    public int restingHrBaselineDays;
    public Double loadNow;
    public Double loadZ;
    public int loadBaselineDays;
    /** True when the personal norm is still young, so the score is preliminary. */
    public boolean preliminary;
    /** True when a body metric (HRV or resting pulse) took part in the score. */
    public boolean usesBodySignals;

    /** A snapshot that says "nothing is known yet". */
    public static ReadinessSnapshot empty() {
        return new ReadinessSnapshot();
    }

    /** The whole number that the screen shows: half goes up (74.5 becomes 75). */
    public int displayScore() {
        return rawScore == null ? 0 : (int) Math.floor(rawScore + 0.5);
    }

    /**
     * The category is taken from the shown number, not from the raw one,
     * so the number and the words can never disagree.
     */
    public Category category() {
        int shown = displayScore();
        if (shown >= ReadinessConfig.SCORE_NORMAL_FROM) {
            return Category.NORMAL;
        }
        return shown >= ReadinessConfig.SCORE_CHECK_FROM ? Category.CHECK_LOAD : Category.REDUCED;
    }

    /** A category of coverage. It says how much data there was, not how right the score is. */
    public Coverage coverageLevel() {
        if (coverage < ReadinessConfig.COVERAGE_TO_SHOW) {
            return Coverage.TOO_LOW;
        }
        if (coverage < ReadinessConfig.COVERAGE_MEDIUM) {
            return Coverage.LIMITED;
        }
        return coverage < ReadinessConfig.COVERAGE_HIGH ? Coverage.MEDIUM : Coverage.HIGH;
    }

    public Component component(Domain domain) {
        for (Component component : components) {
            if (component.domain == domain) {
                return component;
            }
        }
        return null;
    }

    public boolean has(Reason reason) {
        return reasons.contains(reason);
    }
}
