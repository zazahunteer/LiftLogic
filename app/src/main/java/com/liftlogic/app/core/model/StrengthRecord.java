package com.liftlogic.app.core.model;

/**
 * A strength result the user typed in by hand on the Strength records screen.
 * Saved in Firestore at users/{uid}/strengthRecords/{id}.
 * <p>
 * A manual record is deliberately kept apart from training data: it is not a workout, it
 * adds no sets, no volume and no personal-record mark, and editing it never rewrites a past
 * workout. Progress shows it only as a labelled manual marker. Weights are stored in kg,
 * like every other weight of the app; the display converts to lb at the edge.
 */
public class StrengthRecord {

    /** What kind of number this is. Never an estimate: calculated 1RMs live in Progress. */
    public enum Type {
        /** Actual weight and reps of one hard set. */
        BEST_SET,
        /** A single the user really performed. */
        ACTUAL_ONE_REP_MAX,
        /** A load to begin the program with. Applied to the plan only by an explicit action. */
        STARTING_LOAD
    }

    public static final double MAX_KG = 1000;
    public static final int MAX_REPS = 100;
    public static final int MAX_NOTE = 200;
    public static final int MAX_MACHINE_LABEL = 40;

    private String id;
    private String exerciseId;
    /** The local day of the lift (LocalDate.toEpochDay()). */
    private long epochDay;
    private String type;
    /** kg; null for a body-weight best set without added load. */
    private Double weightKg;
    /** null for a starting load; 1 for an actual 1RM. */
    private Integer reps;
    /** The {@link LoadConvention} name at the time of entry, so the meaning survives library edits. */
    private String loadConvention;
    /** For body-weight exercises: true when weightKg is added load (vest, belt). */
    private boolean addedLoad;
    /** Which machine, when machines differ, for example "Gym A plate-loaded". */
    private String machineLabel;
    private String note;
    /** Always "manual" for now; kept so imports can be told apart later. */
    private String source = "manual";
    private long createdAt;
    private long updatedAt;

    /** Empty constructor, Firestore needs it to build the object. */
    public StrengthRecord() {
    }

    public Type typeOrDefault() {
        try {
            return type == null ? Type.BEST_SET : Type.valueOf(type);
        } catch (IllegalArgumentException unknown) {
            return Type.BEST_SET;
        }
    }

    /** Why the record cannot be saved, or null when it is valid. Problems are named per field. */
    public static Problem check(Exercise exercise, Type type, Double weightKg, Integer reps, long epochDay,
            long today) {
        if (exercise == null) {
            return Problem.EXERCISE;
        }
        if (epochDay > today) {
            return Problem.DATE;
        }
        boolean weighted = exercise.isWeighted();
        if (type == Type.STARTING_LOAD || type == Type.ACTUAL_ONE_REP_MAX) {
            if (!weighted) {
                return Problem.TYPE;
            }
        }
        // A loaded exercise needs a weight; a body-weight one may carry optional added load.
        boolean badWeight = weightKg != null
                && (!Double.isFinite(weightKg) || weightKg <= 0 || weightKg > MAX_KG);
        if ((weighted && weightKg == null) || badWeight) {
            return Problem.WEIGHT;
        }
        if (type == Type.BEST_SET && (reps == null || reps < 1 || reps > MAX_REPS)) {
            return Problem.REPS;
        }
        return null;
    }

    /** The field that needs a fix. */
    public enum Problem {EXERCISE, TYPE, WEIGHT, REPS, DATE}

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getExerciseId() {
        return exerciseId;
    }

    public void setExerciseId(String exerciseId) {
        this.exerciseId = exerciseId;
    }

    public long getEpochDay() {
        return epochDay;
    }

    public void setEpochDay(long epochDay) {
        this.epochDay = epochDay;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public Double getWeightKg() {
        return weightKg;
    }

    public void setWeightKg(Double weightKg) {
        this.weightKg = weightKg;
    }

    public Integer getReps() {
        return reps;
    }

    public void setReps(Integer reps) {
        this.reps = reps;
    }

    public String getLoadConvention() {
        return loadConvention;
    }

    public void setLoadConvention(String loadConvention) {
        this.loadConvention = loadConvention;
    }

    public boolean isAddedLoad() {
        return addedLoad;
    }

    public void setAddedLoad(boolean addedLoad) {
        this.addedLoad = addedLoad;
    }

    public String getMachineLabel() {
        return machineLabel;
    }

    public void setMachineLabel(String machineLabel) {
        this.machineLabel = machineLabel;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }

    public long getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(long updatedAt) {
        this.updatedAt = updatedAt;
    }
}
