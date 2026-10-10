package com.liftlogic.app.core.readiness;

import com.liftlogic.app.core.readiness.ReadinessSnapshot.Reason;

/**
 * Turns a readiness snapshot into a SUGGESTION for today's workout.
 *
 * The app never changes the workout by itself. It suggests, the user
 * confirms, and only then {@link #adviceFor(Level)} is given to the
 * progression engine. The plan itself is never rewritten.
 *
 * The size of the changes (about 10-20% and 20-40% of the sets) is a product
 * choice of the first version, not a guarantee and not a medical rule.
 */
public class TrainingAdvisor {

    public enum Level {
        /** Usual readiness: train as planned. */
        AS_PLANNED,
        /** One weak signal: do not change anything yet, warm up and see how it feels. */
        WARM_UP_AND_SEE,
        /** Borderline score and the user confirmed fatigue: a little less volume. */
        REDUCE_VOLUME,
        /** Low score with several bad signals: a clearly lighter session, or move it. */
        LIGHT_OR_MOVE,
        /** New pain: leave out what loads the sore place, the rest of the workout may stay. */
        AVOID_PAIN,
        /** Feeling ill: skip the heavy session. */
        SKIP_HEAVY,
        /** Possibly urgent symptoms: no training advice at all, get medical help. */
        SEEK_HELP,
        /** Not enough data: ask for the check-in instead of ordering rest. */
        NEED_CHECK_IN
    }

    /** Signals that count as "adverse" when the score is low. */
    private static final Reason[] ADVERSE = {
            Reason.SLEEP_BELOW_TARGET, Reason.SLEEP_DEBT, Reason.HRV_BELOW_NORM, Reason.RHR_ABOVE_NORM,
            Reason.LOW_ENERGY, Reason.HIGH_FATIGUE, Reason.HIGH_STRESS, Reason.LOAD_ABOVE_BASELINE};

    public Level suggest(ReadinessSnapshot snapshot) {
        // Symptoms come before any number: a high score does not cancel them.
        if (snapshot.has(Reason.ACUTE_SYMPTOMS)) {
            return Level.SEEK_HELP;
        }
        if (snapshot.has(Reason.ILLNESS)) {
            return Level.SKIP_HEAVY;
        }
        if (snapshot.has(Reason.PAIN)) {
            return Level.AVOID_PAIN;
        }
        return suggestByScore(snapshot);
    }

    /** The part of the suggestion that comes from the score, without the symptoms. */
    public Level suggestByScore(ReadinessSnapshot snapshot) {
        if (!snapshot.showScore) {
            return Level.NEED_CHECK_IN;
        }
        int adverse = 0;
        for (Reason reason : ADVERSE) {
            if (snapshot.has(reason)) {
                adverse++;
            }
        }
        boolean combined = snapshot.has(Reason.COMBINED_WARNING);
        switch (snapshot.category()) {
            case NORMAL:
                return combined ? Level.WARM_UP_AND_SEE : Level.AS_PLANNED;
            case CHECK_LOAD:
                // Only fatigue that the user reported counts as "confirmed".
                return snapshot.has(Reason.HIGH_FATIGUE) || combined ? Level.REDUCE_VOLUME : Level.WARM_UP_AND_SEE;
            default:
                return adverse >= 2 || combined ? Level.LIGHT_OR_MOVE : Level.REDUCE_VOLUME;
        }
    }

    /**
     * The change the progression engine applies after the user agreed.
     * Returns null for levels that change nothing.
     */
    public TrainingAdvice adviceFor(Level level) {
        switch (level) {
            case REDUCE_VOLUME:
                // One set less in single-joint exercises (about 10-20% of the session), no weight increase.
                return new TrainingAdvice(TrainingAdvice.Decision.TRAIN_WITHOUT_PROGRESSION, false, 1, -1, true);
            case LIGHT_OR_MOVE:
            case SKIP_HEAVY:
                // One set less everywhere (about a third of the session) and no attempts to beat records.
                return new TrainingAdvice(TrainingAdvice.Decision.TRAIN_LIGHT, false, 1, -1, false);
            default:
                return null;
        }
    }
}
