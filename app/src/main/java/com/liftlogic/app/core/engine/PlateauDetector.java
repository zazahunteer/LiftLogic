package com.liftlogic.app.core.engine;

import java.util.List;

/**
 * Decides if the progress in an exercise has stopped.
 * It fits a straight line through the best results of the last sessions
 * (linear regression) and looks at the slope of that line.
 */
public final class PlateauDetector {

    public enum Trend {
        NOT_ENOUGH_DATA,
        PROGRESSING,
        PLATEAU,
        REGRESSING
    }

    /** The trend is judged on this many sessions. */
    public static final int SESSIONS = 5;

    /** Growth above this many percent per session counts as progress. */
    private static final double PROGRESS_PERCENT = 0.25;

    /** A drop below this many percent per session counts as getting weaker. */
    private static final double REGRESS_PERCENT = -1.0;

    private PlateauDetector() {
    }

    /**
     * Slope of the least squares line through the values.
     * The x values are 0, 1, 2 and so on, one per session.
     *
     * @return how much the value changes per session, 0 for fewer than two values
     */
    public static double slope(List<Double> values) {
        int count = values.size();
        if (count < 2) {
            return 0;
        }
        double sumX = 0;
        double sumY = 0;
        double sumXY = 0;
        double sumXX = 0;
        for (int x = 0; x < count; x++) {
            double y = values.get(x);
            sumX += x;
            sumY += y;
            sumXY += x * y;
            sumXX += x * x;
        }
        double divider = count * sumXX - sumX * sumX;
        return divider == 0 ? 0 : (count * sumXY - sumX * sumY) / divider;
    }

    /** The slope as a percent of the average value, so light and heavy exercises can be compared. */
    public static double slopePercent(List<Double> values) {
        double sum = 0;
        for (double value : values) {
            sum += value;
        }
        if (values.isEmpty() || sum == 0) {
            return 0;
        }
        return slope(values) / (sum / values.size()) * 100;
    }

    /**
     * @param scores     best result of each session, oldest first
     * @param topWeights heaviest weight of each session, oldest first
     * @return the trend of the last {@link #SESSIONS} sessions
     */
    public static Trend analyze(List<Double> scores, List<Double> topWeights) {
        if (scores.size() < SESSIONS || topWeights.size() < SESSIONS) {
            return Trend.NOT_ENOUGH_DATA;
        }
        List<Double> lastScores = ExerciseHistory.tail(scores, SESSIONS);
        List<Double> lastWeights = ExerciseHistory.tail(topWeights, SESSIONS);

        // A heavier weight than at the start of the window is progress by definition.
        if (lastWeights.get(SESSIONS - 1) > lastWeights.get(0)) {
            return Trend.PROGRESSING;
        }
        double percent = slopePercent(lastScores);
        if (percent > PROGRESS_PERCENT) {
            return Trend.PROGRESSING;
        }
        return percent < REGRESS_PERCENT ? Trend.REGRESSING : Trend.PLATEAU;
    }
}
