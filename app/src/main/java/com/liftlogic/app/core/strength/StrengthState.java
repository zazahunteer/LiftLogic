package com.liftlogic.app.core.strength;

/** What is known about one lift: the level (log of the max), its weekly change, and how sure we are. */
public final class StrengthState {
    double level;
    double slope;
    double p00;
    double p01;
    double p11;
    public long day;
    public int observations;
    /** Sign of the last surprising result: two in a row mean the estimate is wrong, not the day. */
    int surprise;

    public double max() {
        return Math.exp(level);
    }

    /** Change per week, 0.004 means 0.4 percent. */
    public double weeklyGrowth() {
        return slope;
    }

    /** One standard deviation of the weekly change. */
    double growthDoubt() {
        return Math.sqrt(p11);
    }

    /** The rep curve of one person can differ from the average one, and more sets do not fix that. */
    static final double CURVE_DOUBT = StrengthConfig.CURVE_DOUBT;

    /** One standard deviation as a share, 0.03 means plus or minus 3 percent. */
    public double uncertainty() {
        return Math.sqrt(p00 + CURVE_DOUBT * CURVE_DOUBT);
    }

    StrengthState copy() {
        StrengthState c = new StrengthState();
        c.level = level;
        c.slope = slope;
        c.p00 = p00;
        c.p01 = p01;
        c.p11 = p11;
        c.day = day;
        c.observations = observations;
        c.surprise = surprise;
        return c;
    }
}
