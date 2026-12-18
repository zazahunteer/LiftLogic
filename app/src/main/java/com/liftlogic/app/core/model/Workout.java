package com.liftlogic.app.core.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One training session with all its sets.
 * Saved in Firestore at users/{uid}/workouts/{id}.
 * <p>
 */
public class Workout {
    private List<String> deletedSetIds = new ArrayList<>();

    public List<String> getDeletedSetIds() {
        return deletedSetIds;
    }

    public void setDeletedSetIds(List<String> value) {
        deletedSetIds = value == null ? new ArrayList<>() : value;
    }

    private String id;
    private long dateMillis;
    private long epochDay;
    private String gymId;
    private String gymName;
    private int planIndex = -1;
    private boolean finished;
    /** When the user confirmed Finish (device clock), 0 for an open or an older workout. Set once. */
    private long finishedAtMillis;
    private int durationSeconds;
    private int readinessScore = -1;
    /** How hard the whole session felt, 0 to 10. -1 means the user did not answer. */
    private int sessionRpe = -1;
    private long sessionRpeAtMillis;
    /** When the user chose to go on after a long pause. 0 when that never happened. */
    private long resumedAtMillis;
    /** The name of the plan day at the moment of the workout, kept even if the plan changes later. */
    private String planTitle;
    /** The revision of the plan this workout was started from, 0 when unknown. */
    private int planRevision;
    /** The time zone of the phone when the workout started, for example "Asia/Jerusalem". */
    private String zoneId;
    private List<SetEntry> sets = new ArrayList<>();
    /** Ids of the exercises of this session in screen order, also the ones with no sets yet. */
    private List<String> exerciseOrder = new ArrayList<>();
    /** Exercise id to the reason of its target, for example "DELOAD". */
    private Map<String, String> reasons = new HashMap<>();

    private Gym gymSnapshot;
    private Map<String, PlannedExercise> prescriptions = new HashMap<>();
    private Map<String, Integer> restOverrides = new HashMap<>();

    public Gym getGymSnapshot() {
        return gymSnapshot;
    }

    public void setGymSnapshot(Gym value) {
        gymSnapshot = value;
    }

    public Map<String, PlannedExercise> getPrescriptions() {
        return prescriptions;
    }

    public void setPrescriptions(Map<String, PlannedExercise> value) {
        prescriptions = value == null ? new HashMap<>() : value;
    }

    /**
     * Replacements made during this session: new exercise id -> the id it replaced
     * (older workouts have an empty map). Sets already logged keep their original
     * exercise id, so history always shows the variant that was really done. An original
     * that has logged sets stays in the session, closed at the sets it already has.
     */
    private Map<String, String> substitutions = new HashMap<>();
    /** The minutes of the shorter version the user chose for this day, 0 for the usual one. */
    private int shortMinutes;

    public int getShortMinutes() {
        return shortMinutes;
    }

    public void setShortMinutes(int shortMinutes) {
        this.shortMinutes = shortMinutes;
    }

    public Map<String, String> getSubstitutions() {
        return substitutions;
    }

    public void setSubstitutions(Map<String, String> value) {
        substitutions = value == null ? new HashMap<>() : value;
    }

    public Map<String, Integer> getRestOverrides() {
        return restOverrides;
    }

    public void setRestOverrides(Map<String, Integer> value) {
        restOverrides = value == null ? new HashMap<>() : value;
    }

    /** Empty constructor, Firestore needs it to build the object. */
    public Workout() {
    }

    /** Every set of one exercise with the warm-ups, in the order they were logged. For showing. */
    public List<SetEntry> allSetsOf(String exerciseId) {
        List<SetEntry> result = new ArrayList<>();
        for (SetEntry set : sets) {
            if (exerciseId.equals(set.getExerciseId())) {
                result.add(set);
            }
        }
        return result;
    }

    /** All sets of the workout without the warm-ups. Counting and statistics use these. */
    public List<SetEntry> workSets() {
        List<SetEntry> result = new ArrayList<>();
        for (SetEntry set : sets) {
            if (set.countsAsWork()) {
                result.add(set);
            }
        }
        return result;
    }

    /** The moments of the logged sets, for the session clock. */
    public List<Long> setTimes() {
        List<Long> times = new ArrayList<>();
        for (SetEntry set : sets) {
            times.add(set.getTimeMillis());
        }
        return times;
    }

    public long getResumedAtMillis() {
        return resumedAtMillis;
    }

    public void setResumedAtMillis(long resumedAtMillis) {
        this.resumedAtMillis = resumedAtMillis;
    }

    /**
     * The sets the next workout is planned from: no warm-ups, no drop sets, and no sets with two
     * different versions, because nobody knows yet which one is true.
     */
    public List<SetEntry> progressSets(String exerciseId) {
        List<SetEntry> result = new ArrayList<>();
        for (SetEntry set : setsOf(exerciseId)) {
            if (set.fillsPlan() && !set.isSyncConflict() && set.getReps() > 0) {
                result.add(set);
            }
        }
        return result;
    }

    /** The heaviest weight of {@link #progressSets}, or 0. */
    public double progressWeight(String exerciseId) {
        double top = 0;
        for (SetEntry set : progressSets(exerciseId)) {
            top = Math.max(top, set.getWeight());
        }
        return top;
    }

    /** How many of the planned sets of an exercise are done. A drop set belongs to the set before it. */
    public int plannedSetsDone(String exerciseId) {
        int done = 0;
        for (SetEntry set : setsOf(exerciseId)) {
            if (set.fillsPlan()) {
                done++;
            }
        }
        return done;
    }

    /** The working sets of one exercise (no warm-ups), in the order they were logged. */
    public List<SetEntry> setsOf(String exerciseId) {
        List<SetEntry> result = new ArrayList<>();
        for (SetEntry set : sets) {
            if (set.countsAsWork() && exerciseId.equals(set.getExerciseId())) {
                result.add(set);
            }
        }
        return result;
    }

    /** Ids of the exercises in this workout, each one once, in the order of the first set. */
    public List<String> exerciseIds() {
        List<String> ids = new ArrayList<>();
        for (SetEntry set : workSets()) {
            if (!ids.contains(set.getExerciseId())) {
                ids.add(set.getExerciseId());
            }
        }
        return ids;
    }

    /** Total volume: the sum of weight * reps of all sets. */
    public double volume() {
        double total = 0;
        for (SetEntry set : workSets()) {
            total += set.getWeight() * set.getReps();
        }
        return total;
    }

    /** The heaviest weight used for one exercise, or 0 when it was not done. */
    public double topWeight(String exerciseId) {
        double top = 0;
        for (SetEntry set : setsOf(exerciseId)) {
            if (!set.isSyncConflict()) {
                top = Math.max(top, set.getWeight());
            }
        }
        return top;
    }

    /** The best set score of one exercise, or 0 when it was not done. */
    public double bestScore(String exerciseId) {
        double best = 0;
        for (SetEntry set : setsOf(exerciseId)) {
            if (!set.isSyncConflict()) {
                best = Math.max(best, set.score());
            }
        }
        return best;
    }

    /** The reason of the target this exercise had in this workout, or null. */
    public String reasonOf(String exerciseId) {
        return reasons == null ? null : reasons.get(exerciseId);
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public long getDateMillis() {
        return dateMillis;
    }

    public void setDateMillis(long dateMillis) {
        this.dateMillis = dateMillis;
    }

    public long getEpochDay() {
        return epochDay;
    }

    public void setEpochDay(long epochDay) {
        this.epochDay = epochDay;
    }

    public String getGymId() {
        return gymId;
    }

    public void setGymId(String gymId) {
        this.gymId = gymId;
    }

    public String getGymName() {
        return gymName;
    }

    public void setGymName(String gymName) {
        this.gymName = gymName;
    }

    public int getPlanIndex() {
        return planIndex;
    }

    public void setPlanIndex(int planIndex) {
        this.planIndex = planIndex;
    }

    public boolean isFinished() {
        return finished;
    }

    public void setFinished(boolean finished) {
        this.finished = finished;
    }

    public long getFinishedAtMillis() {
        return finishedAtMillis;
    }

    public void setFinishedAtMillis(long finishedAtMillis) {
        this.finishedAtMillis = finishedAtMillis;
    }

    public int getDurationSeconds() {
        return durationSeconds;
    }

    public void setDurationSeconds(int durationSeconds) {
        this.durationSeconds = durationSeconds;
    }

    public int getReadinessScore() {
        return readinessScore;
    }

    public void setReadinessScore(int readinessScore) {
        this.readinessScore = readinessScore;
    }

    public List<SetEntry> getSets() {
        return sets;
    }

    public void setSets(List<SetEntry> sets) {
        this.sets = sets == null ? new ArrayList<SetEntry>() : sets;
    }

    public List<String> getExerciseOrder() {
        return exerciseOrder;
    }

    public void setExerciseOrder(List<String> exerciseOrder) {
        this.exerciseOrder = exerciseOrder == null ? new ArrayList<String>() : exerciseOrder;
    }

    public Map<String, String> getReasons() {
        return reasons;
    }

    public void setReasons(Map<String, String> reasons) {
        this.reasons = reasons == null ? new HashMap<String, String>() : reasons;
    }

    public int getSessionRpe() {
        return sessionRpe;
    }

    /** When the answer was given or changed, 0 when it never was. The newest answer wins between devices. */
    public long getSessionRpeAtMillis() {
        return sessionRpeAtMillis;
    }

    public void setSessionRpeAtMillis(long sessionRpeAtMillis) {
        this.sessionRpeAtMillis = sessionRpeAtMillis;
    }

    /** Records how hard the whole workout was, 1 to 10, or -1 to take the answer back. */
    public void rate(int effort, long nowMillis) {
        sessionRpe = effort >= 1 && effort <= 10 ? effort : -1;
        sessionRpeAtMillis = nowMillis;
    }

    public void setSessionRpe(int sessionRpe) {
        this.sessionRpe = sessionRpe;
    }

    public String getPlanTitle() {
        return planTitle;
    }

    public void setPlanTitle(String planTitle) {
        this.planTitle = planTitle;
    }

    public int getPlanRevision() {
        return planRevision;
    }

    public void setPlanRevision(int planRevision) {
        this.planRevision = planRevision;
    }

    public String getZoneId() {
        return zoneId;
    }

    public void setZoneId(String zoneId) {
        this.zoneId = zoneId;
    }
}
