package com.liftlogic.app.core.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The user and the training settings. Saved in Firestore at users/{uid}.
 */
public class UserProfile {
    private String uid;
    private String name;
    private String email;
    /** Training days of the week: 1 is Monday, 7 is Sunday. */
    private List<Integer> trainingDays = new ArrayList<>();
    /** Names of the {@link MuscleGroup} values the user wants to grow first. */
    private List<String> priorityMuscles = new ArrayList<>();
    /** Ids of exercises the plan must never use. */
    private List<String> excludedExercises = new ArrayList<>();
    /** Extra weekly sets per muscle name, changed when the user accepts a coach suggestion. */
    private Map<String, Integer> extraSets = new HashMap<>();
    private int sleepNeedMinutes = 480;
    private int exercisesPerSession = 5;
    private String activeGymId;
    private String groupId;
    private int nextPlanIndex;
    private List<DayPlan> plan = new ArrayList<>();
    private long createdAt;

    /** The main goal: a name of a {@link Goal} value. */
    private String goal = "HYPERTROPHY";
    /** A name of an {@link Experience} value. */
    private String experience = "BEGINNER";
    /** How long one workout may take, warm-up included. */
    private int sessionMinutes = 60;
    /** Exercise id to the goal of that one lift, for example bench_press to STRENGTH. */
    private Map<String, String> liftGoals = new HashMap<>();
    /** A name of a {@link PlanMode} value. */
    private String planMode = "GENERATED";
    /** Grows every time the plan is replaced. Old workouts keep the number they were done with. */
    private int planRevision;
    /** Where the plan came from: "generated", "manual", "csv", "xlsx" or "json". */
    private String planSource;
    /** The day from which the current plan is in use. */
    private long planStartEpochDay;
    /** Exercises the user added, for example from an imported program. */
    private List<CustomExercise> customExercises = new ArrayList<>();
    /** Year of birth, 0 when the user did not say. */
    private int birthYear;
    /** Height in centimeters, 0 when unknown. */
    private double heightCm;
    /** Body weight in kilograms, 0 when unknown. */
    private double weightKg;
    /** When the body weight was entered. */
    private long weightUpdatedAt;
    /** Which constant of the Mifflin-St Jeor equation to use: "PLUS_5", "MINUS_161", or null to show a range. */
    private String energyEquation;
    /** Daily activity outside the gym: SEDENTARY, LIGHT, MODERATE or HIGH. */
    private String activityLevel = "LIGHT";
    /** MAINTAIN, GAIN or LOSE. */
    private String nutritionGoal = "MAINTAIN";
    /** A calorie target set by hand, 0 to use the estimate. */
    private int manualKcal;
    /** A protein target set by hand, 0 to use the estimate. */
    private int manualProteinG;
    /** True turns off automatic deficits and number scores for food (health conditions, pregnancy, under 18). */
    private boolean gentleNutrition;
    /** False hides the daily number for food. */
    private boolean nutritionScoreEnabled = true;
    /** The Health Connect app the user chose for food data, or null for manual entry. */
    private String nutritionSource;
    /** When the food targets were last changed. */
    private long nutritionTargetsChangedAt;
    /** True after the user agreed that questions and training data go to the AI model. */
    private boolean aiConsent;
    /** KG or LB, for showing weights. Inside the app everything is kilograms. */
    private String units = "KG";
    /** "CM" or "IN" for tape measurements; null follows the weight unit. */
    private String lengthUnits;

    private Integer defaultRestSeconds;
    /** Training in blocks with a planned easy week, null when it is off. */
    private BlockPlan block;
    /** Exercise id to the user's own note on it. */
    private Map<String, String> exerciseNotes = new HashMap<>();
    /** Days without training the user planned. Old ones stay: a past week needs them. */
    private List<TrainingPause> pauses = new ArrayList<>();

    public List<TrainingPause> getPauses() {
        return pauses;
    }

    public void setPauses(List<TrainingPause> pauses) {
        this.pauses = pauses == null ? new ArrayList<TrainingPause>() : pauses;
    }

    public Map<String, String> getExerciseNotes() {
        return exerciseNotes;
    }

    public void setExerciseNotes(Map<String, String> notes) {
        exerciseNotes = notes == null ? new HashMap<String, String>() : notes;
    }

    public BlockPlan getBlock() {
        return block;
    }

    public void setBlock(BlockPlan block) {
        this.block = block;
    }

    public Integer getDefaultRestSeconds() {
        return defaultRestSeconds;
    }

    public void setDefaultRestSeconds(Integer value) {
        defaultRestSeconds = value;
    }

    /** Empty constructor, Firestore needs it to build the object. */
    public UserProfile() {
    }

    public boolean isPriority(MuscleGroup muscle) {
        return priorityMuscles.contains(muscle.name());
    }

    public boolean isExcluded(String exerciseId) {
        return excludedExercises.contains(exerciseId);
    }

    /** Extra weekly sets for one muscle, 0 when nothing was changed. */
    public int extraSetsFor(MuscleGroup muscle) {
        Integer extra = extraSets.get(muscle.name());
        return extra == null ? 0 : extra;
    }

    public boolean hasPlan() {
        return plan != null && !plan.isEmpty();
    }

    /** The plan day that comes next, or null when there is no plan. */
    public DayPlan nextDay() {
        if (!hasPlan()) {
            return null;
        }
        return plan.get(Math.floorMod(nextPlanIndex, plan.size()));
    }

    /** The main training goals the generator knows. */
    public enum Goal {HYPERTROPHY, STRENGTH, GENERAL, MUSCULAR_ENDURANCE}

    public enum Experience {BEGINNER, INTERMEDIATE, ADVANCED}

    /**
     * GENERATED: the app builds the plan and suggests progress.
     * CUSTOM_LOCKED: the user's own program, the app only records.
     * CUSTOM_ADVISED: the user's own program, the app may suggest changes that the user confirms.
     */
    public enum PlanMode {GENERATED, CUSTOM_LOCKED, CUSTOM_ADVISED}

    /** The goal as an enum. Unknown or old values mean hypertrophy. */
    public Goal goalValue() {
        try {
            return Goal.valueOf(goal);
        } catch (RuntimeException unknown) {
            return Goal.HYPERTROPHY;
        }
    }

    public Experience experienceValue() {
        try {
            return Experience.valueOf(experience);
        } catch (RuntimeException unknown) {
            return Experience.BEGINNER;
        }
    }

    public PlanMode planModeValue() {
        try {
            return PlanMode.valueOf(planMode);
        } catch (RuntimeException unknown) {
            return PlanMode.GENERATED;
        }
    }

    /** True when the plan is the user's own and the app must not change it. */
    public boolean planLocked() {
        return planModeValue() == PlanMode.CUSTOM_LOCKED;
    }

    public String getUid() {
        return uid;
    }

    public void setUid(String uid) {
        this.uid = uid;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public List<Integer> getTrainingDays() {
        return trainingDays;
    }

    public void setTrainingDays(List<Integer> trainingDays) {
        this.trainingDays = trainingDays == null ? new ArrayList<Integer>() : trainingDays;
    }

    public List<String> getPriorityMuscles() {
        return priorityMuscles;
    }

    public void setPriorityMuscles(List<String> priorityMuscles) {
        this.priorityMuscles = priorityMuscles == null ? new ArrayList<String>() : priorityMuscles;
    }

    public List<String> getExcludedExercises() {
        return excludedExercises;
    }

    public void setExcludedExercises(List<String> excludedExercises) {
        this.excludedExercises = excludedExercises == null ? new ArrayList<String>() : excludedExercises;
    }

    public Map<String, Integer> getExtraSets() {
        return extraSets;
    }

    public void setExtraSets(Map<String, Integer> extraSets) {
        this.extraSets = extraSets == null ? new HashMap<String, Integer>() : extraSets;
    }

    public int getSleepNeedMinutes() {
        return sleepNeedMinutes;
    }

    public void setSleepNeedMinutes(int sleepNeedMinutes) {
        this.sleepNeedMinutes = sleepNeedMinutes;
    }

    public int getExercisesPerSession() {
        return exercisesPerSession;
    }

    public void setExercisesPerSession(int exercisesPerSession) {
        this.exercisesPerSession = exercisesPerSession;
    }

    public String getActiveGymId() {
        return activeGymId;
    }

    public void setActiveGymId(String activeGymId) {
        this.activeGymId = activeGymId;
    }

    public String getGroupId() {
        return groupId;
    }

    public void setGroupId(String groupId) {
        this.groupId = groupId;
    }

    public int getNextPlanIndex() {
        return nextPlanIndex;
    }

    public void setNextPlanIndex(int nextPlanIndex) {
        this.nextPlanIndex = nextPlanIndex;
    }

    public List<DayPlan> getPlan() {
        return plan;
    }

    public void setPlan(List<DayPlan> plan) {
        this.plan = plan == null ? new ArrayList<DayPlan>() : plan;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }

    public String getGoal() {
        return goal;
    }

    public void setGoal(String goal) {
        this.goal = goal;
    }

    public String getExperience() {
        return experience;
    }

    public void setExperience(String experience) {
        this.experience = experience;
    }

    public int getSessionMinutes() {
        return sessionMinutes;
    }

    public void setSessionMinutes(int sessionMinutes) {
        this.sessionMinutes = sessionMinutes;
    }

    public Map<String, String> getLiftGoals() {
        return liftGoals;
    }

    public void setLiftGoals(Map<String, String> liftGoals) {
        this.liftGoals = liftGoals;
    }

    public String getPlanMode() {
        return planMode;
    }

    public void setPlanMode(String planMode) {
        this.planMode = planMode;
    }

    public int getPlanRevision() {
        return planRevision;
    }

    public void setPlanRevision(int planRevision) {
        this.planRevision = planRevision;
    }

    public String getPlanSource() {
        return planSource;
    }

    public void setPlanSource(String planSource) {
        this.planSource = planSource;
    }

    public long getPlanStartEpochDay() {
        return planStartEpochDay;
    }

    public void setPlanStartEpochDay(long planStartEpochDay) {
        this.planStartEpochDay = planStartEpochDay;
    }

    public List<CustomExercise> getCustomExercises() {
        return customExercises;
    }

    public void setCustomExercises(List<CustomExercise> customExercises) {
        this.customExercises = customExercises;
    }

    public int getBirthYear() {
        return birthYear;
    }

    public void setBirthYear(int birthYear) {
        this.birthYear = birthYear;
    }

    public double getHeightCm() {
        return heightCm;
    }

    public void setHeightCm(double heightCm) {
        this.heightCm = heightCm;
    }

    public double getWeightKg() {
        return weightKg;
    }

    public void setWeightKg(double weightKg) {
        this.weightKg = weightKg;
    }

    public long getWeightUpdatedAt() {
        return weightUpdatedAt;
    }

    public void setWeightUpdatedAt(long weightUpdatedAt) {
        this.weightUpdatedAt = weightUpdatedAt;
    }

    public String getEnergyEquation() {
        return energyEquation;
    }

    public void setEnergyEquation(String energyEquation) {
        this.energyEquation = energyEquation;
    }

    public String getActivityLevel() {
        return activityLevel;
    }

    public void setActivityLevel(String activityLevel) {
        this.activityLevel = activityLevel;
    }

    public String getNutritionGoal() {
        return nutritionGoal;
    }

    public void setNutritionGoal(String nutritionGoal) {
        this.nutritionGoal = nutritionGoal;
    }

    public int getManualKcal() {
        return manualKcal;
    }

    public void setManualKcal(int manualKcal) {
        this.manualKcal = manualKcal;
    }

    public int getManualProteinG() {
        return manualProteinG;
    }

    public void setManualProteinG(int manualProteinG) {
        this.manualProteinG = manualProteinG;
    }

    public boolean isGentleNutrition() {
        return gentleNutrition;
    }

    public void setGentleNutrition(boolean gentleNutrition) {
        this.gentleNutrition = gentleNutrition;
    }

    public boolean isNutritionScoreEnabled() {
        return nutritionScoreEnabled;
    }

    public void setNutritionScoreEnabled(boolean nutritionScoreEnabled) {
        this.nutritionScoreEnabled = nutritionScoreEnabled;
    }

    public String getNutritionSource() {
        return nutritionSource;
    }

    public void setNutritionSource(String nutritionSource) {
        this.nutritionSource = nutritionSource;
    }

    public long getNutritionTargetsChangedAt() {
        return nutritionTargetsChangedAt;
    }

    public void setNutritionTargetsChangedAt(long nutritionTargetsChangedAt) {
        this.nutritionTargetsChangedAt = nutritionTargetsChangedAt;
    }

    public boolean isAiConsent() {
        return aiConsent;
    }

    public void setAiConsent(boolean aiConsent) {
        this.aiConsent = aiConsent;
    }

    public String getUnits() {
        return units;
    }

    public void setUnits(String units) {
        this.units = units;
    }

    public String getLengthUnits() {
        return lengthUnits;
    }

    public void setLengthUnits(String lengthUnits) {
        this.lengthUnits = lengthUnits;
    }

    /** True when tape measurements are shown in inches. */
    public boolean inches() {
        return lengthUnits == null ? "lb".equalsIgnoreCase(units) : "IN".equalsIgnoreCase(lengthUnits);
    }
}
