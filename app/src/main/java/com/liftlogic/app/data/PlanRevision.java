package com.liftlogic.app.data;

import com.google.gson.Gson;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.UserProfile;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * A copy of a plan at the moment it was replaced by a newer one.
 * Saved in Firestore at users/{uid}/plans/{revision}.
 *
 * Nothing is lost when the user builds a new plan or imports a program:
 * the old plan stays here and can be brought back.
 */
public class PlanRevision {

    private int revision;
    private List<DayPlan> plan = new ArrayList<>();
    /** "generated", "edited", "restored", "manual", "csv", "xlsx" or "json". */
    private String source;
    private String mode;
    private long startEpochDay;
    private long replacedAtMillis;

    /** The plan became the user's own by an edit of its days. */
    public static final String SOURCE_EDITED = "edited";
    /** An older version the user took back. */
    public static final String SOURCE_RESTORED = "restored";

    /** Empty constructor, Firestore needs it to build the object. */
    public PlanRevision() {
    }

    /** A deep copy: a later edit of the plan does not reach it. */
    public static List<DayPlan> copyOf(List<DayPlan> plan) {
        Gson gson = new Gson();
        return new ArrayList<>(Arrays.asList(gson.fromJson(gson.toJson(plan), DayPlan[].class)));
    }

    /** All edits of one calendar day are one version, so ten small changes do not make ten plans. */
    public static boolean continuesEdit(UserProfile profile, long today) {
        return SOURCE_EDITED.equals(profile.getPlanSource()) && profile.getPlanStartEpochDay() == today;
    }

    public int getRevision() {
        return revision;
    }

    public void setRevision(int revision) {
        this.revision = revision;
    }

    public List<DayPlan> getPlan() {
        return plan;
    }

    public void setPlan(List<DayPlan> plan) {
        this.plan = plan == null ? new ArrayList<DayPlan>() : plan;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public String getMode() {
        return mode;
    }

    public void setMode(String mode) {
        this.mode = mode;
    }

    public long getStartEpochDay() {
        return startEpochDay;
    }

    public void setStartEpochDay(long startEpochDay) {
        this.startEpochDay = startEpochDay;
    }

    public long getReplacedAtMillis() {
        return replacedAtMillis;
    }

    public void setReplacedAtMillis(long replacedAtMillis) {
        this.replacedAtMillis = replacedAtMillis;
    }
}
