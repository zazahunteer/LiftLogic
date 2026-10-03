package com.liftlogic.app.core.readiness;

import com.liftlogic.app.core.readiness.ReadinessSnapshot.Component;
import com.liftlogic.app.core.readiness.ReadinessSnapshot.Domain;
import com.liftlogic.app.core.readiness.ReadinessSnapshot.Gap;
import com.liftlogic.app.core.readiness.ReadinessSnapshot.Reason;
import com.liftlogic.app.core.readiness.ReadinessSnapshot.Status;

import com.liftlogic.app.core.model.BodyArea;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Readiness score, version readiness_v2. A hint for today's training load,
 * from 0 to 100. It is NOT a percent of muscle recovery, not a chance of
 * injury and not a diagnosis.
 *
 * Four parts ("domains") are scored from 0 to 100, each with a quality q from
 * 0 to 1 that says how usable its data was:
 *
 *   sleep       S, weight 0.30   last night and the three nights before it
 *   autonomic   A, weight 0.25   night HRV and resting pulse against the personal norm
 *   wellbeing   U, weight 0.30   the three check-in answers
 *   load        L, weight 0.15   recent training load against the usual load
 *
 *   coverage C = sum(weight * q)
 *   score    R = sum(weight * q * domainScore) / C
 *
 * A missing domain has q = 0 and is simply left out of both sums. Nothing is
 * guessed in its place. When C is too low the number is not shown at all.
 *
 * All numbers live in {@link ReadinessConfig}. The class has no Android code,
 * so every rule is checked by unit tests on the computer.
 */
public class ReadinessEngine {
    private static final long DAY_MILLIS = 24 * 3600_000L;
    private static final double HOUR_MILLIS = 3600_000.0;

    /** Everything the calculation needs. The same input always gives the same answer. */
    public static final class Input {
        /** The moment the score is for. Data measured after this moment is not used. */
        public long asOfMillis;
        /** The recovery day of that moment, as days since 1970-01-01 in the user's zone. */
        public long todayEpochDay;
        /** Local midnight at the start of that day. */
        public long todayStartMillis;
        public double sleepTargetMinutes = 480;
        /** Today and the days before it, in any order. */
        public List<DayMetrics> days = new ArrayList<>();
        /** The latest check-in, or null. */
        public CheckIn checkIn;
        /** Finished sessions of the last weeks, in any order. */
        public List<LoadSession> sessions = new ArrayList<>();
        /** The first day from which the workout log is kept, or -1 when unknown. */
        public long logStartEpochDay = -1;
    }

    public ReadinessSnapshot compute(Input in) {
        ReadinessSnapshot out = new ReadinessSnapshot();
        out.asOfMillis = in.asOfMillis;
        out.sleepTargetHours = in.sleepTargetMinutes / 60.0;

        DayMetrics today = find(in.days, in.todayEpochDay);

        Component sleep = sleep(in, today, out);
        Component autonomic = autonomic(in, today, out);
        Component wellbeing = wellbeing(in, out);
        Component load = load(in, out);
        out.components.add(sleep);
        out.components.add(autonomic);
        out.components.add(wellbeing);
        out.components.add(load);

        aggregate(out);

        addGaps(out);
        addSymptomReasons(in, out);
        addCombinedSignals(wellbeing, out);
        return out;
    }

    /**
     * C = sum(w * q), R = sum(w * q * score) / C, and the rule that decides
     * whether the number may be shown.
     */
    static void aggregate(ReadinessSnapshot out) {
        // Only present, valid parts are summed. There is never a "0 * unknown".
        double coverage = 0;
        double weighted = 0;
        int strongDomains = 0;
        for (Component part : out.components) {
            if (part.score == null || part.quality <= 0) {
                continue;
            }
            coverage += part.weight * part.quality;
            weighted += part.weight * part.quality * part.score;
            if (part.quality >= ReadinessConfig.DOMAIN_QUALITY_TO_COUNT) {
                strongDomains++;
            }
        }
        out.coverage = coverage;
        out.rawScore = coverage > 0 ? weighted / coverage : null;

        boolean sleepOrCheckIn = strong(out.component(Domain.SLEEP)) || strong(out.component(Domain.WELLBEING));
        out.showScore = out.rawScore != null
                && coverage >= ReadinessConfig.COVERAGE_TO_SHOW - 1e-9
                && strongDomains >= ReadinessConfig.DOMAINS_TO_SHOW
                && sleepOrCheckIn;
    }

    private static boolean strong(Component part) {
        return part != null && part.score != null && part.quality >= ReadinessConfig.DOMAIN_QUALITY_TO_COUNT;
    }

    /** What the user can do to get a number. The minimum coverage itself never goes down. */
    private static void addGaps(ReadinessSnapshot out) {
        out.loadDaysLeft = Math.max(0, ReadinessConfig.LOAD_BASELINE_MIN_DAYS - out.loadBaselineDays);
        if (out.showScore) {
            return;
        }
        if (out.component(Domain.WELLBEING).score == null) {
            out.gaps.add(Gap.CHECK_IN);
        }
        if (out.component(Domain.SLEEP).score == null) {
            out.gaps.add(Gap.SLEEP);
        }
        if (out.unratedRecently) {
            out.gaps.add(Gap.RATE_WORKOUT);
        } else if (out.loadDaysLeft > 0) {
            out.gaps.add(Gap.LOAD_DAYS);
        }
    }

    /** D(h, T) = clamp(100 - 30 * max(0, T - h), 0, 100), hours. Sleeping longer than the target costs nothing. */
    static double nightScore(double hours, double targetHours) {
        return clamp(100 - ReadinessConfig.SLEEP_POINTS_PER_MISSING_HOUR * Math.max(0, targetHours - hours), 0, 100);
    }

    private Component sleep(Input in, DayMetrics today, ReadinessSnapshot out) {
        if (today == null || !today.hasValidSleep()) {
            return new Component(Domain.SLEEP, null, 0, ReadinessConfig.W_SLEEP, Status.MISSING);
        }
        // The night must have ended before "now" and not longer than a day ago.
        if (today.sleepEndMillis > 0 && (today.sleepEndMillis > in.asOfMillis
                || in.asOfMillis - today.sleepEndMillis > ReadinessConfig.SLEEP_FRESH_MILLIS)) {
            return new Component(Domain.SLEEP, null, 0, ReadinessConfig.W_SLEEP, Status.STALE);
        }
        double target = in.sleepTargetMinutes / 60.0;
        double lastHours = today.sleepMinutes / 60.0;
        double last = nightScore(lastHours, target);

        double sum = 0;
        int nights = 0;
        for (DayMetrics day : in.days) {
            long daysAgo = in.todayEpochDay - day.epochDay;
            if (daysAgo >= 1 && daysAgo <= ReadinessConfig.PREVIOUS_NIGHTS && day.hasValidSleep()) {
                sum += nightScore(day.sleepMinutes / 60.0, target);
                nights++;
            }
        }
        // Last night is not counted a second time inside the "previous nights" average.
        double score = nights == 0 ? last
                : ReadinessConfig.LAST_NIGHT_SHARE * last + (1 - ReadinessConfig.LAST_NIGHT_SHARE) * (sum / nights);
        double quality = today.sleepSourceQuality
                * (ReadinessConfig.SLEEP_QUALITY_BASE + ReadinessConfig.SLEEP_QUALITY_PER_NIGHT * nights);

        out.lastNightHours = lastHours;
        out.previousNights = nights;
        if (last < 100) {
            out.reasons.add(Reason.SLEEP_BELOW_TARGET);
        }
        if (nights > 0 && sum / nights < 85) {
            out.reasons.add(Reason.SLEEP_DEBT);
        }
        Status status = today.sleepSourceQuality < 1 || nights < ReadinessConfig.PREVIOUS_NIGHTS
                ? Status.PARTIAL : Status.OK;
        return new Component(Domain.SLEEP, score, Math.min(1, quality), ReadinessConfig.W_SLEEP, status);
    }

    private Component autonomic(Input in, DayMetrics today, ReadinessSnapshot out) {
        double qualityHrv = 0;
        double qualityRhr = 0;
        Double hrvScore = null;
        Double rhrScore = null;
        boolean youngNorm = false;

        if (today != null && today.hasValidHrv()) {
            // The norm is built only from days measured by the same source and method.
            List<Double> logs = new ArrayList<>();
            for (DayMetrics day : in.days) {
                if (inBaselineWindow(in, day) && day.hasValidHrv() && same(day.hrvKey, today.hrvKey)) {
                    logs.add(Math.log(day.hrvMs));
                }
            }
            out.hrvBaselineDays = logs.size();
            double maturity = maturity(logs.size());
            if (maturity > 0) {
                double mu = median(logs);
                double sigma = Math.max(ReadinessConfig.MAD_SCALE * mad(logs, mu), ReadinessConfig.HRV_LOG_SIGMA_FLOOR);
                double z = clamp((Math.log(today.hrvMs) - mu) / sigma, -ReadinessConfig.Z_LIMIT, ReadinessConfig.Z_LIMIT);
                // HRV above the norm gives a limited bonus: a high value alone does not prove great readiness.
                hrvScore = clamp(ReadinessConfig.NORM_SCORE + ReadinessConfig.POINTS_PER_Z * Math.min(z, 1),
                        ReadinessConfig.SIGNAL_MIN, ReadinessConfig.SIGNAL_MAX);
                qualityHrv = maturity;
                youngNorm |= maturity < 1;
                out.hrvZ = z;
                out.hrvScore = hrvScore;
                if (z <= -1) {
                    out.reasons.add(Reason.HRV_BELOW_NORM);
                } else if (z >= 2) {
                    out.reasons.add(Reason.HRV_UNUSUALLY_HIGH);
                }
            }
        }

        if (today != null && today.hasValidRestingHr()) {
            List<Double> values = new ArrayList<>();
            for (DayMetrics day : in.days) {
                if (inBaselineWindow(in, day) && day.hasValidRestingHr()
                        && same(day.restingHrKey, today.restingHrKey)) {
                    values.add(day.restingHr);
                }
            }
            out.restingHrBaselineDays = values.size();
            double maturity = maturity(values.size());
            if (maturity > 0) {
                double mu = median(values);
                double sigma = Math.max(ReadinessConfig.MAD_SCALE * mad(values, mu), ReadinessConfig.RHR_SIGMA_FLOOR);
                double z = clamp((today.restingHr - mu) / sigma, -ReadinessConfig.Z_LIMIT, ReadinessConfig.Z_LIMIT);
                // A higher pulse than usual lowers the score. A lower one gives a limited bonus.
                rhrScore = clamp(ReadinessConfig.NORM_SCORE - ReadinessConfig.POINTS_PER_Z * Math.max(z, -1),
                        ReadinessConfig.SIGNAL_MIN, ReadinessConfig.SIGNAL_MAX);
                qualityRhr = maturity;
                youngNorm |= maturity < 1;
                out.restingHrZ = z;
                out.restingHrScore = rhrScore;
                if (z >= 1) {
                    out.reasons.add(Reason.RHR_ABOVE_NORM);
                }
            }
        }

        double quality = ReadinessConfig.W_HRV_IN_AUTONOMIC * qualityHrv
                + ReadinessConfig.W_RHR_IN_AUTONOMIC * qualityRhr;
        if (quality <= 0) {
            boolean measuredToday = today != null && (today.hasValidHrv() || today.hasValidRestingHr());
            return new Component(Domain.AUTONOMIC, null, 0, ReadinessConfig.W_AUTONOMIC,
                    measuredToday ? Status.NO_BASELINE : Status.MISSING);
        }
        double sum = 0;
        if (hrvScore != null) {
            sum += ReadinessConfig.W_HRV_IN_AUTONOMIC * qualityHrv * hrvScore;
        }
        if (rhrScore != null) {
            sum += ReadinessConfig.W_RHR_IN_AUTONOMIC * qualityRhr * rhrScore;
        }
        out.preliminary = youngNorm;
        out.usesBodySignals = true;
        return new Component(Domain.AUTONOMIC, sum / quality, quality, ReadinessConfig.W_AUTONOMIC,
                youngNorm ? Status.PRELIMINARY : (hrvScore == null || rhrScore == null ? Status.PARTIAL : Status.OK));
    }

    /** The 28 days before today. Today is never part of its own norm. */
    private static boolean inBaselineWindow(Input in, DayMetrics day) {
        long daysAgo = in.todayEpochDay - day.epochDay;
        return daysAgo >= 1 && daysAgo <= ReadinessConfig.BASELINE_DAYS && !day.excludedFromBaseline;
    }

    /** 0 below 7 days, 0.6 for 7 to 13, 0.85 for 14 to 20, 1 from 21 days. */
    static double maturity(int days) {
        if (days < ReadinessConfig.BASELINE_MIN_DAYS) {
            return 0;
        }
        if (days < ReadinessConfig.BASELINE_WORKING_DAYS) {
            return ReadinessConfig.MATURITY_PRELIMINARY;
        }
        return days < ReadinessConfig.BASELINE_MATURE_DAYS ? ReadinessConfig.MATURITY_WORKING : 1;
    }

    private Component wellbeing(Input in, ReadinessSnapshot out) {
        CheckIn checkIn = in.checkIn;
        if (checkIn == null || checkIn.answered() == 0) {
            return new Component(Domain.WELLBEING, null, 0, ReadinessConfig.W_WELLBEING, Status.MISSING);
        }
        if (!isFresh(checkIn, in.asOfMillis)) {
            return new Component(Domain.WELLBEING, null, 0, ReadinessConfig.W_WELLBEING, Status.STALE);
        }
        double sum = 0;
        if (CheckIn.valid(checkIn.getEnergy())) {
            sum += 25.0 * (checkIn.getEnergy() - 1);
            if (checkIn.getEnergy() <= 2) {
                out.reasons.add(Reason.LOW_ENERGY);
            }
        }
        if (CheckIn.valid(checkIn.getFatigue())) {
            sum += 25.0 * (5 - checkIn.getFatigue());
            if (checkIn.getFatigue() >= 4) {
                out.reasons.add(Reason.HIGH_FATIGUE);
            }
        }
        if (CheckIn.valid(checkIn.getStress())) {
            sum += 25.0 * (5 - checkIn.getStress());
            if (checkIn.getStress() >= 4) {
                out.reasons.add(Reason.HIGH_STRESS);
            }
        }
        int answered = checkIn.answered();
        return new Component(Domain.WELLBEING, sum / answered, answered / 3.0, ReadinessConfig.W_WELLBEING,
                answered == 3 ? Status.OK : Status.PARTIAL);
    }

    static boolean isFresh(CheckIn checkIn, long asOfMillis) {
        return checkIn.getTimeMillis() <= asOfMillis
                && asOfMillis - checkIn.getTimeMillis() <= ReadinessConfig.CHECK_IN_FRESH_MILLIS;
    }

    /** B(t) = sum(load_i * exp(-hoursSinceEnd_i / 36)) over the sessions of the last 7 days before t. */
    static double residualLoad(List<LoadSession> sessions, long atMillis) {
        double total = 0;
        for (LoadSession session : sessions) {
            long ago = atMillis - session.endMillis;
            if (session.hasLoad() && ago >= 0 && ago <= ReadinessConfig.LOAD_WINDOW_DAYS * DAY_MILLIS) {
                total += session.load() * Math.exp(-(ago / HOUR_MILLIS) / ReadinessConfig.LOAD_DECAY_HOURS);
            }
        }
        return total;
    }

    /** The median load right after the workouts of the past days, 0 when there were none. */
    private static double usualPeak(Input in) {
        List<Double> peaks = new ArrayList<>();
        for (LoadSession session : in.sessions) {
            long ago = in.todayStartMillis - session.endMillis;
            if (session.hasLoad() && ago >= 0 && ago <= ReadinessConfig.BASELINE_DAYS * DAY_MILLIS
                    && isLoadKnown(in.sessions, session.endMillis)) {
                peaks.add(residualLoad(in.sessions, session.endMillis));
            }
        }
        return peaks.isEmpty() ? 0 : median(peaks);
    }

    /** False while a longer session without an answer is still a real part of the load. */
    static boolean isLoadKnown(List<LoadSession> sessions, long atMillis) {
        for (LoadSession session : sessions) {
            long ago = atMillis - session.endMillis;
            if (session.isSignificant() && !session.hasLoad()
                    && ago >= 0 && ago <= ReadinessConfig.UNRATED_BLOCKS_MILLIS) {
                return false;
            }
        }
        return true;
    }

    private Component load(Input in, ReadinessSnapshot out) {
        // The usual load: B at the end of each full past day, rest days included. Days with an
        // unanswered workout behind them are left out: their load is unknown, not low.
        List<Double> past = new ArrayList<>();
        if (in.logStartEpochDay >= 0) {
            for (int daysAgo = 1; daysAgo <= ReadinessConfig.BASELINE_DAYS; daysAgo++) {
                long day = in.todayEpochDay - daysAgo;
                if (day < in.logStartEpochDay) {
                    break;
                }
                long endOfDay = in.todayStartMillis - (daysAgo - 1) * DAY_MILLIS;
                if (isLoadKnown(in.sessions, endOfDay)) {
                    past.add(residualLoad(in.sessions, endOfDay));
                }
            }
        }
        out.loadBaselineDays = past.size();
        double maturity = past.size() < ReadinessConfig.LOAD_BASELINE_MIN_DAYS ? 0
                : past.size() < ReadinessConfig.BASELINE_MATURE_DAYS ? ReadinessConfig.LOAD_MATURITY_WORKING : 1;

        // How complete the log of the last 7 days is. A missing RPE is not replaced by a guess.
        int significant = 0;
        int withRpe = 0;
        for (LoadSession session : in.sessions) {
            long ago = in.asOfMillis - session.endMillis;
            if (ago >= 0 && ago <= ReadinessConfig.LOAD_WINDOW_DAYS * DAY_MILLIS && session.isSignificant()) {
                significant++;
                if (session.hasLoad()) {
                    withRpe++;
                }
            }
        }
        double completeness;
        boolean everRated = false;
        for (LoadSession session : in.sessions) {
            everRated |= session.hasLoad();
        }
        out.unratedRecently = !isLoadKnown(in.sessions, in.asOfMillis);
        if (!everRated || out.unratedRecently) {
            // A skipped answer is not zero load.
            completeness = 0;
        } else if (significant == 0) {
            // No sessions in the log is not proof of rest: maybe they were just not written down.
            completeness = ReadinessConfig.LOG_PARTIAL;
        } else if (withRpe == significant) {
            completeness = 1;
        } else {
            completeness = withRpe > 0 ? ReadinessConfig.LOG_PARTIAL : 0;
        }

        double quality = maturity * completeness;
        if (quality <= 0) {
            return new Component(Domain.LOAD, null, 0, ReadinessConfig.W_LOAD,
                    maturity <= 0 ? Status.NO_BASELINE : Status.MISSING);
        }
        double now = residualLoad(in.sessions, in.asOfMillis);
        double mu = median(past);
        double sigma = Math.max(ReadinessConfig.MAD_SCALE * mad(past, mu), ReadinessConfig.LOAD_SIGMA_FLOOR);
        double z = (now - mu) / sigma;
        double score = clamp(ReadinessConfig.LOAD_MAX - ReadinessConfig.POINTS_PER_Z * Math.max(0, z),
                ReadinessConfig.LOAD_MIN, ReadinessConfig.LOAD_MAX);
        out.loadNow = now;
        out.loadZ = z;
        // Every workout lifts the load over a rest day, so z alone would warn after each normal one.
        if (z >= 1 && now > ReadinessConfig.LOAD_ABOVE_USUAL_PEAK * usualPeak(in)) {
            out.reasons.add(Reason.LOAD_ABOVE_BASELINE);
        }
        return new Component(Domain.LOAD, score, quality, ReadinessConfig.W_LOAD,
                quality < 1 ? Status.PARTIAL : Status.OK);
    }

    /** Symptoms hold for the whole day they were reported, also when the answers for the score are too old. */
    private void addSymptomReasons(Input in, ReadinessSnapshot out) {
        CheckIn checkIn = in.checkIn;
        if (checkIn == null || (!isFresh(checkIn, in.asOfMillis) && checkIn.getTimeMillis() < in.todayStartMillis)) {
            return;
        }
        if (checkIn.isAcuteSymptoms()) {
            out.reasons.add(Reason.ACUTE_SYMPTOMS);
        }
        if (checkIn.isIll()) {
            out.reasons.add(Reason.ILLNESS);
        }
        if (checkIn.isPain()) {
            out.reasons.add(Reason.PAIN);
            out.painAreas.addAll(BodyArea.fromNames(checkIn.getPainAreas()));
        }
        if (!checkIn.getSoreMuscles().isEmpty()) {
            out.reasons.add(Reason.MUSCLE_SORENESS);
        }
    }

    private void addCombinedSignals(Component wellbeing, ReadinessSnapshot out) {
        boolean feelsBad = wellbeing.score != null && wellbeing.score < 50;
        // The watch says "great" and the person says "bad": show the conflict, do not average it away.
        if (out.has(Reason.HRV_UNUSUALLY_HIGH) && feelsBad) {
            out.reasons.add(Reason.SIGNALS_DISAGREE);
        }
        // Higher pulse, lower HRV and feeling bad together: a reason to be careful, not a diagnosis.
        boolean pulseUp = out.restingHrZ != null && out.restingHrZ >= 1.5;
        boolean hrvDown = out.hrvZ != null && out.hrvZ <= -1.5;
        if (pulseUp && hrvDown && feelsBad) {
            out.reasons.add(Reason.COMBINED_WARNING);
        }
    }

    static double median(List<Double> values) {
        List<Double> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        int size = sorted.size();
        if (size == 0) {
            return 0;
        }
        return size % 2 == 1 ? sorted.get(size / 2) : (sorted.get(size / 2 - 1) + sorted.get(size / 2)) / 2;
    }

    /** Median absolute deviation: the typical distance from the median. */
    static double mad(List<Double> values, double center) {
        List<Double> distances = new ArrayList<>();
        for (double value : values) {
            distances.add(Math.abs(value - center));
        }
        return median(distances);
    }

    static double clamp(double value, double low, double high) {
        return Math.max(low, Math.min(high, value));
    }

    private static boolean same(String first, String second) {
        return first == null ? second == null : first.equals(second);
    }

    private static DayMetrics find(List<DayMetrics> days, long epochDay) {
        for (DayMetrics day : days) {
            if (day.epochDay == epochDay) {
                return day;
            }
        }
        return null;
    }
}
