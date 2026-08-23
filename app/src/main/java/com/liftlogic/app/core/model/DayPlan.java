package com.liftlogic.app.core.model;

import java.util.ArrayList;
import java.util.List;

/**
 * One training day of the weekly plan.
 */
public class DayPlan {

    /** What a day trains. The label is the title of a generated day. */
    public enum Kind {
        FULL("Full body"),
        UPPER("Upper body"),
        LOWER("Lower body"),
        PUSH("Push"),
        PULL("Pull"),
        LEGS("Legs"),
        ARMS("Arms and abs");

        private final String label;

        Kind(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    private String title;
    /** A name of a {@link Kind} value, or null for a day of the user or of an older version. */
    private String kind;
    private List<PlannedExercise> exercises = new ArrayList<>();
    /** One sentence that explains the day: why these exercises, where the priority is. */
    private String note;
    /** Estimated length of the day in minutes, as a range. 0 when not calculated. */
    private int minutesLow;
    private int minutesHigh;

    private Integer defaultRestSeconds;

    public Integer getDefaultRestSeconds() {
        return defaultRestSeconds;
    }

    public void setDefaultRestSeconds(Integer value) {
        defaultRestSeconds = value;
    }

    /** Empty constructor, Firestore needs it to build the object. */
    public DayPlan() {
    }

    public DayPlan(String title, List<PlannedExercise> exercises) {
        this.title = title;
        this.exercises = exercises;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getKind() {
        return kind;
    }

    public void setKind(String kind) {
        this.kind = kind;
    }

    public List<PlannedExercise> getExercises() {
        return exercises;
    }

    public void setExercises(List<PlannedExercise> exercises) {
        this.exercises = exercises == null ? new ArrayList<PlannedExercise>() : exercises;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public int getMinutesLow() {
        return minutesLow;
    }

    public void setMinutesLow(int minutesLow) {
        this.minutesLow = minutesLow;
    }

    public int getMinutesHigh() {
        return minutesHigh;
    }

    public void setMinutesHigh(int minutesHigh) {
        this.minutesHigh = minutesHigh;
    }
}
