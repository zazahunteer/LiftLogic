package com.liftlogic.app.core.readiness;

import java.util.ArrayList;
import java.util.List;

/**
 * The short "how do you feel" answer of one day.
 * 0 in a scale means "not answered". It never means a measured zero.
 * Saved in Firestore inside the day document.
 */
public class CheckIn {
    /** 1 very low ... 5 high. 0 = not answered. */
    private int energy;
    /** 1 minimal ... 5 strong. 0 = not answered. */
    private int fatigue;
    /** 1 low ... 5 high. 0 = not answered. */
    private int stress;
    /** Names of muscle groups with usual soreness after training. */
    private List<String> soreMuscles = new ArrayList<>();
    /** Pain in a joint or an injury. It is a different thing from muscle soreness. */
    private boolean pain;
    private String painNote;
    /** Names of {@link com.liftlogic.app.core.model.BodyArea} values. Empty in older check-ins. */
    private List<String> painAreas = new ArrayList<>();
    /** Fever or feeling clearly ill. */
    private boolean ill;
    /** Chest pain, fainting, strong shortness of breath: training advice stops here. */
    private boolean acuteSymptoms;
    private long timeMillis;
    /**
     * The checks the user explicitly answered with Yes or No: "pain",
     * "ill", "acute" and "soreness". Older check-ins have none, so their unchecked boxes are
     * shown as "Not answered", never as a confirmed No. The engine still reads the booleans.
     */
    private List<String> answeredChecks = new ArrayList<>();

    public static final String CHECK_PAIN = "pain";
    public static final String CHECK_ILL = "ill";
    public static final String CHECK_ACUTE = "acute";
    public static final String CHECK_SORENESS = "soreness";

    public List<String> getAnsweredChecks() {
        return answeredChecks;
    }

    public void setAnsweredChecks(List<String> answeredChecks) {
        this.answeredChecks = answeredChecks == null ? new ArrayList<String>() : answeredChecks;
    }

    /** True for Yes, false for an explicit No, null when it was not answered. */
    public Boolean answer(String check, boolean value) {
        if (value) {
            return true;
        }
        return answeredChecks.contains(check) ? Boolean.FALSE : null;
    }

    /** Empty constructor, Firestore needs it to build the object. */
    public CheckIn() {
    }

    /** How many of the three scales were answered. */
    public int answered() {
        return (valid(energy) ? 1 : 0) + (valid(fatigue) ? 1 : 0) + (valid(stress) ? 1 : 0);
    }

    public static boolean valid(int answer) {
        return answer >= 1 && answer <= 5;
    }

    public int getEnergy() {
        return energy;
    }

    public void setEnergy(int energy) {
        this.energy = energy;
    }

    public int getFatigue() {
        return fatigue;
    }

    public void setFatigue(int fatigue) {
        this.fatigue = fatigue;
    }

    public int getStress() {
        return stress;
    }

    public void setStress(int stress) {
        this.stress = stress;
    }

    public List<String> getSoreMuscles() {
        return soreMuscles;
    }

    public void setSoreMuscles(List<String> soreMuscles) {
        this.soreMuscles = soreMuscles == null ? new ArrayList<String>() : soreMuscles;
    }

    public boolean isPain() {
        return pain;
    }

    public void setPain(boolean pain) {
        this.pain = pain;
    }

    public List<String> getPainAreas() {
        return painAreas;
    }

    public void setPainAreas(List<String> painAreas) {
        this.painAreas = painAreas == null ? new ArrayList<String>() : painAreas;
    }

    public String getPainNote() {
        return painNote;
    }

    public void setPainNote(String painNote) {
        this.painNote = painNote;
    }

    public boolean isIll() {
        return ill;
    }

    public void setIll(boolean ill) {
        this.ill = ill;
    }

    public boolean isAcuteSymptoms() {
        return acuteSymptoms;
    }

    public void setAcuteSymptoms(boolean acuteSymptoms) {
        this.acuteSymptoms = acuteSymptoms;
    }

    public long getTimeMillis() {
        return timeMillis;
    }

    public void setTimeMillis(long timeMillis) {
        this.timeMillis = timeMillis;
    }
}
