package com.liftlogic.app.data;

import com.liftlogic.app.core.engine.PlanFulfilment;
import com.liftlogic.app.core.engine.Week;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;
import java.util.Objects;
import java.util.List;
import java.time.LocalDate;

/**
 * The weekly numbers of one member of a group.
 * Saved in Firestore at groups/{groupId}/members/{uid}.
 */
public class GroupMember {

    private String uid;
    private String name;
    /** The Monday of the week these numbers belong to, as days since 1970-01-01. */
    private long weekStart;
    private int weeklySets;
    /** Only for older versions of the app, which still order the table by it. */
    private double weeklyVolume;
    /** How much of the own plan is done. All three are 0 in the rows of older versions. */
    private int plannedWorkouts;
    private int doneWorkouts;
    private int planPercent;
    private long updatedAt;

    /** Empty constructor, Firestore needs it to build the object. */
    public GroupMember() {
    }

    public GroupMember(String uid, String name, long weekStart, int weeklySets,
                       double weeklyVolume, long updatedAt) {
        this.uid = uid;
        this.name = name;
        this.weekStart = weekStart;
        this.weeklySets = weeklySets;
        this.weeklyVolume = weeklyVolume;
        this.updatedAt = updatedAt;
    }

    /** The line of the user for the week of the groups that this day belongs to. */
    static GroupMember of(String uid, UserProfile profile, List<Workout> workouts, LocalDate today) {
        long weekStart = Week.groupStart(today);
        Week.Totals totals = Week.totals(workouts, weekStart);
        PlanFulfilment plan = PlanFulfilment.of(workouts, profile, weekStart);
        GroupMember row = new GroupMember(uid, profile.getName(), weekStart, totals.sets, totals.volume,
                System.currentTimeMillis());
        row.plannedWorkouts = plan.planned;
        row.doneWorkouts = plan.done;
        row.planPercent = plan.percent;
        return row;
    }

    /** True when the table would look the same with the other row. */
    boolean sameResult(GroupMember other) {
        return Objects.equals(name, other.name) && weekStart == other.weekStart && weeklySets == other.weeklySets
                && plannedWorkouts == other.plannedWorkouts && doneWorkouts == other.doneWorkouts
                && planPercent == other.planPercent;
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

    public long getWeekStart() {
        return weekStart;
    }

    public void setWeekStart(long weekStart) {
        this.weekStart = weekStart;
    }

    public int getWeeklySets() {
        return weeklySets;
    }

    public void setWeeklySets(int weeklySets) {
        this.weeklySets = weeklySets;
    }

    public double getWeeklyVolume() {
        return weeklyVolume;
    }

    public void setWeeklyVolume(double weeklyVolume) {
        this.weeklyVolume = weeklyVolume;
    }

    public int getPlannedWorkouts() {
        return plannedWorkouts;
    }

    public void setPlannedWorkouts(int plannedWorkouts) {
        this.plannedWorkouts = plannedWorkouts;
    }

    public int getDoneWorkouts() {
        return doneWorkouts;
    }

    public void setDoneWorkouts(int doneWorkouts) {
        this.doneWorkouts = doneWorkouts;
    }

    public int getPlanPercent() {
        return planPercent;
    }

    public void setPlanPercent(int planPercent) {
        this.planPercent = planPercent;
    }

    public long getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(long updatedAt) {
        this.updatedAt = updatedAt;
    }
}
