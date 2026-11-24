package com.liftlogic.app.data.ai;

import com.liftlogic.app.core.body.BodyLedger;
import com.liftlogic.app.core.body.Measurement;
import com.liftlogic.app.core.engine.VolumeCalculator;
import com.liftlogic.app.core.engine.WeeklyStats;
import com.liftlogic.app.core.insight.FoodWeek;
import com.liftlogic.app.core.insight.LiftComparison;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.core.nutrition.NutritionDay;
import com.liftlogic.app.core.readiness.CheckIn;
import com.liftlogic.app.core.readiness.DayMetrics;
import com.liftlogic.app.data.DayLog;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The context packet of one Coach request: a small, versioned JSON object
 * built by the app for one question or review and one recipient.
 *
 * <ul>
 * <li>Only categories the user approved for this recipient are read
 *     ({@link SharePolicy}). Health Connect data and anything derived from it
 *     is never read here, so it can't leak through a summary.</li>
 * <li>Only what the question needs: an exercise question gets the completed
 *     sets of that exact variant, a weekly review gets goals, trends and their
 *     limits, a question about the app gets nothing personal. A withheld
 *     category is not even named.</li>
 * <li>Every block carries its dates, units, origin, coverage and an evidence
 *     id. The ids map to the records only in {@link Result#evidence}, which
 *     stays on the phone.</li>
 * <li>No notes, no record ids, no symptoms; only "the app's safety guidance is
 *     active" when it is.</li>
 * </ul>
 * Pure Java (org.json), tested on the computer.
 */
public final class CoachPacket {
    public static final int SCHEMA_VERSION = 1;
    static final String ORIGIN_SETS = "LiftLogic completed sets";
    static final String ORIGIN_TYPED = "typed in LiftLogic";
    static final String ORIGIN_SELF_REPORT = "self-report in LiftLogic";

    public enum Mode { CHAT, REVIEW }

    /** What an evidence id stands for; kept on the phone to open the records in the app. */
    public static final class Evidence {
        public final String id;
        public final String category;
        /** Workout, set or measurement ids, for the in-app link. Never sent. */
        public final List<String> refs;
        /** The numbers the packet states, so an answer's numbers can be checked against them. */
        public final List<Double> values;

        Evidence(String id, String category, List<String> refs, List<Double> values) {
            this.id = id;
            this.category = category;
            this.refs = refs;
            this.values = values;
        }
    }

    public static final class Result {
        public final JSONObject json;
        public final Map<String, Evidence> evidence = new LinkedHashMap<>();
        /** The approved categories this packet really used. */
        public final Set<SharePolicy.Category> used = EnumSet.noneOf(SharePolicy.Category.class);
        /** Kinds of data that exist on this phone but are not sent; for the on-device preview only. */
        public final Set<SharePolicy.DeviceCategory> keptOnDevice = EnumSet.noneOf(SharePolicy.DeviceCategory.class);
        public final LocalDate asOf;

        Result(JSONObject json, LocalDate asOf) {
            this.json = json;
            this.asOf = asOf;
        }

        public String text() {
            return json.toString();
        }

        public boolean personal() {
            return !used.isEmpty();
        }
    }

    private CoachPacket() {
    }

    /**
     * @param question the user's question in chat mode, or null for the review
     * @param allowed  categories this recipient may receive
     * @param compact  the smaller packet after a context overflow
     */
    public static Result build(CoachContext.Data data, QuestionTopics topics, Mode mode, String question,
                               Set<SharePolicy.Category> allowed, boolean compact) {
        LocalDate today = Instant.ofEpochMilli(data.nowMillis).atZone(data.zone).toLocalDate();
        JSONObject json = new JSONObject();
        Result result = new Result(json, today);
        try {
            json.put("schemaVersion", SCHEMA_VERSION);
            json.put("mode", mode == Mode.CHAT ? "chat" : "review");
            json.put("asOfLocalDate", today.toString());
            if (question != null) {
                json.put("question", question);
            }
            boolean review = mode == Mode.REVIEW;
            if (!topics.appHelp) {
                if (allowed.contains(SharePolicy.Category.TRAINING)) {
                    training(json, result, data, topics, review, compact, today);
                }
                if (allowed.contains(SharePolicy.Category.CHECK_IN) && (topics.recovery || review)) {
                    checkIn(json, result, data, today);
                }
                if (allowed.contains(SharePolicy.Category.MANUAL_SLEEP) && (topics.recovery || review)) {
                    typedSleep(json, result, data, today);
                }
                if (allowed.contains(SharePolicy.Category.MANUAL_BODY) && (topics.body || review)) {
                    body(json, result, data, today);
                }
                if (allowed.contains(SharePolicy.Category.MANUAL_FOOD) && (topics.nutrition || review)) {
                    food(json, result, data, today);
                }
                if (!result.used.isEmpty()) {
                    units(json, data.profile);
                }
            }
        } catch (JSONException impossible) {
            throw new IllegalStateException(impossible);
        }
        keptOnDevice(result, data);
        return result;
    }

    private static void training(JSONObject json, Result result, CoachContext.Data data, QuestionTopics topics,
                                 boolean review, boolean compact, LocalDate today) throws JSONException {
        UserProfile profile = data.profile;
        List<String> ids = topics.exerciseIds;
        int max = compact ? 1 : ids.size();
        JSONArray exercises = new JSONArray();
        for (int i = 0; i < ids.size() && i < max; i++) {
            JSONObject exercise = exercise(result, data, ids.get(i), exercises.length() + 1);
            if (exercise != null) {
                exercises.put(exercise);
            }
        }
        if (exercises.length() == 1) {
            json.put("exercise", exercises.get(0));
        } else if (exercises.length() > 1) {
            json.put("exercises", exercises);
        } else if (!ids.isEmpty()) {
            json.put("exercise", new JSONObject().put("variant", CoachContext.nameOf(ids.get(0)))
                    .put("completedSessions", 0).put("origin", ORIGIN_SETS));
        }
        if (topics.program || review) {
            JSONObject goals = new JSONObject();
            goals.put("training", profile.goalValue());
            goals.put("experience", profile.experienceValue());
            goals.put("trainingDaysPerWeek", profile.getTrainingDays().size());
            goals.put("sessionMinutes", profile.getSessionMinutes());
            if (profile.getLiftGoals() != null && !profile.getLiftGoals().isEmpty()) {
                JSONObject lifts = new JSONObject();
                for (Map.Entry<String, String> entry : profile.getLiftGoals().entrySet()) {
                    lifts.put(CoachContext.nameOf(entry.getKey()), entry.getValue().toLowerCase(Locale.US));
                }
                goals.put("liftGoals", lifts);
            }
            json.put("goals", goals);
            json.put("program", PlanFacts.of(profile, today));
            week(json, result, data, today, compact);
        }
        result.used.add(SharePolicy.Category.TRAINING);
    }

    /** The exact variant: completed sets at one rep count, earliest against latest. */
    private static JSONObject exercise(Result result, CoachContext.Data data, String id, int number)
            throws JSONException {
        LiftComparison lift = LiftComparison.of(data.workouts, id);
        if (lift == null || lift.latest == null) {
            return null;
        }
        String evidenceId = "lift-" + number;
        JSONObject out = new JSONObject();
        out.put("variant", CoachContext.nameOf(id));
        out.put("metric", lift.byReps ? "most reps in one completed set"
                : "heaviest completed set of " + repWord(lift.repBasis));
        List<String> refs = new ArrayList<>();
        List<Double> values = new ArrayList<>();
        if (lift.earlier != null) {
            out.put("earlier", point(lift.earlier, lift.byReps));
            refs.add(lift.earlier.workoutId + "/" + lift.earlier.setId);
            values.add(lift.byReps ? lift.earlier.reps : lift.earlier.kg);
        }
        out.put("latest", point(lift.latest, lift.byReps));
        refs.add(lift.latest.workoutId + "/" + lift.latest.setId);
        values.add(lift.byReps ? lift.latest.reps : lift.latest.kg);
        Double change = lift.change();
        if (change != null) {
            out.put(lift.byReps ? "deltaReps" : "deltaKg", round(change));
            values.add(round(change));
        } else {
            out.put("comparableSessions", lift.comparableSessions);
            out.put("limitation", "too few comparable sessions for a change");
        }
        out.put("evidenceId", evidenceId);
        out.put("origin", ORIGIN_SETS);
        result.evidence.put(evidenceId, new Evidence(evidenceId, "TRAINING", refs, values));
        return out;
    }

    private static JSONObject point(LiftComparison.Point point, boolean byReps) throws JSONException {
        JSONObject out = new JSONObject().put("date", LocalDate.ofEpochDay(point.day).toString());
        if (!byReps) {
            out.put("kg", round(point.kg));
        }
        return out.put("reps", point.reps);
    }

    private static void week(JSONObject json, Result result, CoachContext.Data data, LocalDate today,
                             boolean compact) throws JSONException {
        WeeklyStats stats = WeeklyStats.build(data.workouts, data.profile, today.toEpochDay());
        JSONObject week = new JSONObject();
        week.put("from", today.minusDays(6).toString());
        week.put("to", today.toString());
        week.put("completedWorkouts", stats.getWorkouts());
        week.put("workSets", stats.getSets());
        List<Double> values = new ArrayList<>();
        Collections.addAll(values, (double) stats.getWorkouts(), (double) stats.getSets());
        if (stats.getWorkouts() > 0 && !compact) {
            JSONArray below = new JSONArray();
            for (MuscleGroup muscle : stats.getBelow()) {
                VolumeCalculator.Target target = VolumeCalculator.targetFor(muscle, data.profile);
                below.put(new JSONObject().put("muscle", muscle.name())
                        .put("sets", round(stats.getMuscleSets().get(muscle)))
                        .put("targetMin", target.min).put("targetMax", target.max));
            }
            week.put("weeklySetsBelowTarget", below);
            JSONArray stuck = new JSONArray();
            for (Exercise exercise : stats.getStuckExercises()) {
                stuck.put(exercise.getName());
            }
            if (stuck.length() > 0) {
                week.put("noRecentProgress", stuck);
            }
        }
        int finished = 0;
        long last = -1;
        for (Workout workout : data.workouts) {
            if (workout.isFinished()) {
                finished++;
                last = Math.max(last, workout.getEpochDay());
            }
        }
        week.put("completedWorkoutsLoaded", finished);
        if (last >= 0) {
            week.put("lastCompletedWorkout", LocalDate.ofEpochDay(last).toString());
        }
        week.put("evidenceId", "week-1");
        week.put("origin", ORIGIN_SETS);
        json.put("trainingWeek", week);
        result.evidence.put("week-1", new Evidence("week-1", "TRAINING", new ArrayList<String>(), values));
    }

    private static void checkIn(JSONObject json, Result result, CoachContext.Data data, LocalDate today)
            throws JSONException {
        for (long day = today.toEpochDay(); day >= today.toEpochDay() - 1; day--) {
            DayLog log = data.dayLogs.get(day);
            CheckIn checkIn = log == null ? null : log.getCheckIn();
            if (checkIn == null) {
                continue;
            }
            JSONObject out = new JSONObject();
            out.put("date", LocalDate.ofEpochDay(day).toString());
            out.put("scale", "1 low to 5 high; a missing answer was skipped");
            putAnswer(out, "energy", checkIn.getEnergy());
            putAnswer(out, "fatigue", checkIn.getFatigue());
            putAnswer(out, "stress", checkIn.getStress());
            if (checkIn.getSoreMuscles() != null && !checkIn.getSoreMuscles().isEmpty()) {
                JSONArray sore = new JSONArray();
                for (String muscle : checkIn.getSoreMuscles()) {
                    sore.put(muscle);
                }
                out.put("soreMuscleGroups", sore);
            }
            out.put("evidenceId", "checkin-1");
            out.put("origin", ORIGIN_SELF_REPORT);
            json.put("checkIn", out);
            if (checkIn.isPain() || checkIn.isIll() || checkIn.isAcuteSymptoms()) {
                // The details stay on the phone; the app's reviewed guidance handles them.
                json.put("safetyGuidanceActive", true);
            }
            result.evidence.put("checkin-1", new Evidence("checkin-1", "CHECK_IN", new ArrayList<String>(),
                    new ArrayList<Double>()));
            result.used.add(SharePolicy.Category.CHECK_IN);
            return;
        }
    }

    private static void putAnswer(JSONObject out, String key, int answer) throws JSONException {
        if (CheckIn.valid(answer)) {
            out.put(key, answer);
        }
    }

    private static void typedSleep(JSONObject json, Result result, CoachContext.Data data, LocalDate today)
            throws JSONException {
        long newest = -1;
        Integer minutes = null;
        for (DayLog log : data.dayLogs.values()) {
            if (log.getManualSleepMinutes() != null && log.getEpochDay() <= today.toEpochDay()
                    && log.getEpochDay() > newest) {
                newest = log.getEpochDay();
                minutes = log.getManualSleepMinutes();
            }
        }
        if (minutes == null || today.toEpochDay() - newest > 1) {
            return;
        }
        json.put("typedSleep", new JSONObject().put("nightEnding", LocalDate.ofEpochDay(newest).toString())
                .put("hours", round(minutes / 60.0)).put("evidenceId", "sleep-1").put("origin", ORIGIN_TYPED));
        List<Double> values = new ArrayList<>();
        values.add(round(minutes / 60.0));
        result.evidence.put("sleep-1", new Evidence("sleep-1", "MANUAL_SLEEP", new ArrayList<String>(), values));
        result.used.add(SharePolicy.Category.MANUAL_SLEEP);
    }

    private static void body(JSONObject json, Result result, CoachContext.Data data, LocalDate today)
            throws JSONException {
        List<Measurement> typed = new ArrayList<>();
        for (Measurement m : data.measurements) {
            // Imported scale readings are on-device only; typed ones may be approved.
            if (!m.isImported()) {
                typed.add(m);
            }
        }
        List<BodyLedger.DayValue> days = BodyLedger.daily(typed, "WEIGHT", data.weightPreferred, null);
        if (days.isEmpty()) {
            return;
        }
        JSONObject out = new JSONObject();
        List<String> refs = new ArrayList<>();
        List<Double> values = new ArrayList<>();
        BodyLedger.Comparison weeks = BodyLedger.compareWeeks(days, today.toEpochDay());
        if (weeks.change != null) {
            out.put("earlier", window(weeks.earlier));
            out.put("later", window(weeks.later));
            out.put("changeKg", round(weeks.change));
            out.put("rule", "mean of one value per day; each 7-day window needs at least 3 measured days");
            values.add(round(weeks.earlier.mean));
            values.add(round(weeks.later.mean));
            values.add(round(weeks.change));
        } else {
            BodyLedger.DayValue last = days.get(days.size() - 1);
            out.put("latest", new JSONObject().put("date", LocalDate.ofEpochDay(last.day).toString())
                    .put("kg", round(last.value)));
            out.put("measuredDaysInLast14", weeks.earlier.measuredDays + weeks.later.measuredDays);
            out.put("limitation", "too few measured days for a weekly comparison");
            values.add(round(last.value));
            refs.add(last.measurement.id);
        }
        String goal = data.profile.getNutritionGoal();
        if (goal != null) {
            out.put("statedBodyWeightGoal", goal.toLowerCase(Locale.US));
        }
        out.put("evidenceId", "body-1");
        out.put("origin", ORIGIN_TYPED);
        json.put("bodyWeight", out);
        for (BodyLedger.DayValue day : days) {
            if (day.day > today.toEpochDay() - 14) {
                refs.add(day.measurement.id);
            }
        }
        result.evidence.put("body-1", new Evidence("body-1", "MANUAL_BODY", refs, values));
        result.used.add(SharePolicy.Category.MANUAL_BODY);
    }

    private static JSONObject window(BodyLedger.Window window) throws JSONException {
        return new JSONObject().put("from", LocalDate.ofEpochDay(window.fromDay).toString())
                .put("to", LocalDate.ofEpochDay(window.toDay).toString()).put("meanKg", round(window.mean))
                .put("measuredDays", window.measuredDays).put("windowDays", window.lengthDays());
    }

    private static void food(JSONObject json, Result result, CoachContext.Data data, LocalDate today)
            throws JSONException {
        if (data.profile.getNutritionSource() != null) {
            return; // the chosen food source is an app via Health Connect: on-device only
        }
        long toDay = today.toEpochDay() - 1;
        JSONObject out = new JSONObject();
        List<Double> values = new ArrayList<>();
        FoodWeek.Average energy = FoodWeek.average(data.nutritionOf, FoodWeek.Nutrient.ENERGY, toDay);
        FoodWeek.Average protein = FoodWeek.average(data.nutritionOf, FoodWeek.Nutrient.PROTEIN, toDay);
        out.put("from", LocalDate.ofEpochDay(energy.fromDay).toString());
        out.put("to", LocalDate.ofEpochDay(energy.toDay).toString());
        out.put("completeDays", energy.completeDays);
        out.put("partialDays", energy.partialDays);
        out.put("rule", "a weekly average needs at least 4 days the user marked complete that carry the nutrient");
        if (energy.average != null) {
            out.put("averageKcalOnCompleteDays", Math.round(energy.average));
            out.put("energyDays", energy.completeDaysWithField);
            values.add((double) Math.round(energy.average));
        }
        if (protein.average != null) {
            out.put("averageProteinGOnCompleteDays", Math.round(protein.average));
            out.put("proteinDays", protein.completeDaysWithField);
            values.add((double) Math.round(protein.average));
        }
        JSONObject targets = new JSONObject();
        if (data.profile.getManualKcal() > 0) {
            targets.put("kcal", data.profile.getManualKcal());
            values.add((double) data.profile.getManualKcal());
        }
        if (data.profile.getManualProteinG() > 0) {
            targets.put("proteinG", data.profile.getManualProteinG());
            values.add((double) data.profile.getManualProteinG());
        }
        if (targets.length() > 0) {
            out.put("savedTargets", targets);
        }
        NutritionDay day = data.nutritionOf.apply(today.toEpochDay());
        if (day != null && day.hasAnything()) {
            JSONObject todayJson = new JSONObject().put("complete", day.isComplete());
            if (day.getKcal() != null) {
                todayJson.put("kcal", Math.round(day.getKcal()));
            }
            if (day.getProteinG() != null) {
                todayJson.put("proteinG", Math.round(day.getProteinG()));
            }
            out.put("today", todayJson);
        }
        out.put("evidenceId", "food-1");
        out.put("origin", ORIGIN_TYPED);
        json.put("food", out);
        result.evidence.put("food-1", new Evidence("food-1", "MANUAL_FOOD", new ArrayList<String>(), values));
        result.used.add(SharePolicy.Category.MANUAL_FOOD);
    }

    private static void units(JSONObject json, UserProfile profile) throws JSONException {
        boolean pounds = "lb".equalsIgnoreCase(profile.getUnits());
        json.put("displayUnits", new JSONObject().put("mass", pounds ? "lb" : "kg"));
    }

    private static void keptOnDevice(Result result, CoachContext.Data data) {
        for (DayMetrics day : data.healthDays) {
            if (day.sleepOrigin != null) {
                result.keptOnDevice.add(SharePolicy.DeviceCategory.WATCH_SLEEP);
            }
            if (day.hrvMs != null || day.restingHr != null) {
                result.keptOnDevice.add(SharePolicy.DeviceCategory.RESTING_METRICS);
            }
        }
        if (!data.healthDays.isEmpty()) {
            result.keptOnDevice.add(SharePolicy.DeviceCategory.READINESS_SCORE);
        }
        if (data.profile.getNutritionSource() != null) {
            result.keptOnDevice.add(SharePolicy.DeviceCategory.IMPORTED_FOOD);
        }
        for (Measurement m : data.measurements) {
            if (m.isImported()) {
                result.keptOnDevice.add(SharePolicy.DeviceCategory.SCALE_READINGS);
                break;
            }
        }
    }

    private static String repWord(int reps) {
        String[] words = {"zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
                "eleven", "twelve"};
        return reps >= 0 && reps < words.length ? words[reps] : String.valueOf(reps);
    }

    static double round(double value) {
        return Math.round(value * 10) / 10.0;
    }

    /** The categories in a stable order, for labels. */
    public static List<SharePolicy.Category> sorted(Set<SharePolicy.Category> categories) {
        List<SharePolicy.Category> list = new ArrayList<>(categories);
        Collections.sort(list);
        return list;
    }
}
