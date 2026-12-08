package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.BlockPlan;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.readiness.TrainingAdvice;

/**
 * One block of training: some weeks of progress and then one easy week, planned from the start. Weights and
 * sets grow until the body needs a rest, and the easy week gives it before the progress stops by itself.
 */
public final class TrainingBlock {
    public static final int MIN_WEEKS = 4;
    public static final int MAX_WEEKS = 8;
    private static final int WEEK = 7;
    /** The easy week: the weight goes down a tenth and every exercise loses a set, so the movement stays trained. */
    private static final double EASY_WEIGHT = 0.9;
    private static final int EASY_SETS = -1;

    /** The first days of its weeks. A paused week is no week of the block, so there may be gaps. */
    private final long[] starts;
    /** The first day of this block. */
    public final long from;
    public final int weeks;
    /** The number of the week, from 1. */
    public final int week;

    private TrainingBlock(long[] starts, int week) {
        this.starts = starts;
        this.from = starts[0];
        this.weeks = starts.length;
        this.week = week;
    }

    /** @return the block of this day, or null without blocks. The app never changes a locked plan, so it has none. */
    public static TrainingBlock of(UserProfile profile, long day) {
        BlockPlan plan = profile == null ? null : profile.getBlock();
        if (plan == null || plan.isLiftGoal() || profile.planLocked() || day < plan.getStartEpochDay()
                || plan.getWeeks() < MIN_WEEKS || plan.getWeeks() > MAX_WEEKS) {
            return null;
        }
        long[] starts = PauseCalendar.of(profile.getPauses()).blockWeeks(plan.getStartEpochDay(), plan.getWeeks(), day);
        return new TrainingBlock(starts, PauseCalendar.weekOf(starts, day));
    }

    /** How long a block suits this person: with more experience the weights are heavier and the rest comes sooner. */
    public static int suggestedWeeks(UserProfile profile) {
        switch (profile.experienceValue()) {
            case ADVANCED:
                return 5;
            case INTERMEDIATE:
                return 6;
            default:
                return MAX_WEEKS;
        }
    }

    /** The choice that makes the week with this first day the easy one of its block. */
    public static BlockPlan endingWith(long weekStart, int weeks) {
        return endingWith(weekStart, weeks, new UserProfile());
    }

    /** The same for a person who had a pause: the weeks before it still belong to the block. */
    public static BlockPlan endingWith(long weekStart, int weeks, UserProfile profile) {
        return new BlockPlan(weeks, PauseCalendar.of(profile.getPauses()).startOfBlockEndingWith(weekStart, weeks));
    }

    /** The last week of the block is the easy one. */
    public boolean isEasyWeek() {
        return isEasy(week);
    }

    public boolean isEasy(int number) {
        return number == weeks;
    }

    public long firstDayOf(int number) {
        return starts[number - 1];
    }

    public long lastDayOf(int number) {
        return firstDayOf(number) + WEEK - 1;
    }

    /** What the easy week changes in every target, or null in the other weeks. */
    public TrainingAdvice advice() {
        return isEasyWeek() ? new TrainingAdvice(TrainingAdvice.Decision.PLANNED_EASY_WEEK, false, EASY_WEIGHT, EASY_SETS)
                : null;
    }
}
