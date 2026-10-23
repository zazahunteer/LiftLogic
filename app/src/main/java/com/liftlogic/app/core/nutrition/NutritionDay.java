package com.liftlogic.app.core.nutrition;

/**
 * What is known about the food of one day. Every nutrient can be null:
 * null means "the source did not say", and it is never treated as 0 grams.
 * Saved in Firestore inside the day document.
 */
public class NutritionDay {
    public static final String SOURCE_MANUAL = "manual";

    private Double kcal;
    private Double proteinG;
    private Double carbsG;
    private Double fatG;
    /** "manual", or the package of the app that wrote the data to Health Connect. */
    private String source;
    /** True only after the user said "this day is complete". Low calories never prove an incomplete day. */
    private boolean complete;
    private long updatedAt;
    /**
     * True when the user typed totals for a day although a food app is the chosen source
     *. Then these totals are the day and the imported ones are kept aside,
     * so "Use imported total" can bring them back. The two are never added together.
     */
    private boolean override;

    /** Empty constructor, Firestore needs it to build the object. */
    public NutritionDay() {
    }

    /** True when at least one number is known. */
    public boolean hasAnything() {
        return kcal != null || proteinG != null || carbsG != null || fatG != null;
    }

    public Double getKcal() {
        return kcal;
    }

    public void setKcal(Double kcal) {
        this.kcal = kcal;
    }

    public Double getProteinG() {
        return proteinG;
    }

    public void setProteinG(Double proteinG) {
        this.proteinG = proteinG;
    }

    public Double getCarbsG() {
        return carbsG;
    }

    public void setCarbsG(Double carbsG) {
        this.carbsG = carbsG;
    }

    public Double getFatG() {
        return fatG;
    }

    public void setFatG(Double fatG) {
        this.fatG = fatG;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public boolean isComplete() {
        return complete;
    }

    public void setComplete(boolean complete) {
        this.complete = complete;
    }

    public boolean isOverride() {
        return override;
    }

    public void setOverride(boolean override) {
        this.override = override;
    }

    public long getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(long updatedAt) {
        this.updatedAt = updatedAt;
    }
}
