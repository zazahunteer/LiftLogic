package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.PlannedExercise.Role;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Gives a lift its days of the week: one heavy, one with volume at least 48 hours away from it, and a light
 * one when a third day is there. Strength needs practice more often, not more heavy sets.
 */
final class FocusDays {
    private static final int WEEK = 7;
    /** 48 hours: with a day between them the heavy sets are not done tired. */
    private static final int DAYS_APART = 2;
    /** Two lifts share a day more easily than two heavy lifts. */
    private static final int HEAVY_WEIGHT = 3;

    private FocusDays() {
    }

    /**
     * @param possible the days this lift may be done on, in the order of the week
     * @return the heavy day always, the others only when the week has a place for them
     */
    static Map<Role, PlanDay> choose(List<PlanDay> possible) {
        Map<Role, PlanDay> result = new EnumMap<>(Role.class);
        PlanDay heavy = null;
        PlanDay volume = null;
        int best = Integer.MAX_VALUE;
        for (PlanDay first : possible) {
            for (PlanDay second : possible) {
                int cost = load(first) + second.lines.size() + (first.weekday < second.weekday ? 0 : 1);
                if (apart(first, second) >= DAYS_APART && cost < best) {
                    heavy = first;
                    volume = second;
                    best = cost;
                }
            }
        }
        if (heavy == null) {
            for (PlanDay day : possible) {
                heavy = heavy == null || load(day) < load(heavy) ? day : heavy;
            }
        }
        if (heavy != null) {
            result.put(Role.STRENGTH_PRIORITY, heavy);
        }
        if (volume != null) {
            result.put(Role.VOLUME_PRIORITY, volume);
            PlanDay light = lightDay(possible, heavy, volume);
            if (light != null) {
                result.put(Role.LIGHT_PRACTICE, light);
            }
        }
        return result;
    }

    private static PlanDay lightDay(List<PlanDay> possible, PlanDay heavy, PlanDay volume) {
        PlanDay light = null;
        for (PlanDay day : possible) {
            boolean rested = apart(day, heavy) >= DAYS_APART && apart(day, volume) >= DAYS_APART;
            if (rested && (light == null || day.lines.size() < light.lines.size())) {
                light = day;
            }
        }
        return light;
    }

    private static int load(PlanDay day) {
        int load = day.lines.size();
        for (PlanLine line : day.lines) {
            load += line.role == Role.STRENGTH_PRIORITY ? HEAVY_WEIGHT : 0;
        }
        return load;
    }

    /** Days between two days of a week that goes round, 0 for the same day. */
    private static int apart(PlanDay first, PlanDay second) {
        int days = Math.abs(first.weekday - second.weekday);
        return Math.min(days, WEEK - days);
    }
}
