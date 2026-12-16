package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.Workout;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * What a start has to ask the server for. Old workouts almost never change, so the newest ones are read and
 * the rest is only counted. A different number, or a week since the last time, means: read everything.
 */
public final class RecentRefresh {
    private static final long FULL_EVERY_MILLIS = 7 * 86_400_000L;

    private RecentRefresh() {
    }

    /** @param lastFull when everything was read the last time, 0 for never */
    public static boolean needsAll(long lastFull, long now) {
        return lastFull <= 0 || now < lastFull || now - lastFull >= FULL_EVERY_MILLIS;
    }

    /**
     * The fresh workouts, then the older ones this phone already has.
     *
     * @param fresh the newest workouts of the server, the newest first
     * @param asked how many were asked for; when fewer came, there are no older ones
     */
    public static List<Workout> join(List<Workout> fresh, List<Workout> known, int asked) {
        List<Workout> all = new ArrayList<>(fresh);
        if (fresh.size() < asked) {
            return all;
        }
        Set<String> ids = new HashSet<>();
        for (Workout workout : fresh) {
            ids.add(workout.getId());
        }
        long oldest = fresh.get(fresh.size() - 1).getDateMillis();
        for (Workout workout : known) {
            if (workout.getDateMillis() <= oldest && !ids.contains(workout.getId())) {
                all.add(workout);
            }
        }
        return all;
    }

    /**
     * Adds the next, older page. A page starts with the moment of the last workout of the history: two
     * workouts can have the same moment, and a page that starts after it would lose one of them.
     *
     * @return how many workouts were new; 0 means that there is nothing older
     */
    public static int addPage(List<Workout> history, List<Workout> page) {
        Set<String> ids = new HashSet<>();
        for (Workout workout : history) {
            ids.add(workout.getId());
        }
        int added = 0;
        for (Workout workout : page) {
            if (ids.add(workout.getId())) {
                history.add(workout);
                added++;
            }
        }
        return added;
    }

    /**
     * Whether the workouts of this phone are all there are, so "best ever" may be said.
     *
     * @param onPhone   how many were found on the phone
     * @param firstPage how many are read first; with less than that there are no older ones
     * @param confirmed how many there were when the phone and the server agreed the last time, 0 for never
     */
    public static boolean isWhole(int onPhone, int firstPage, int confirmed) {
        return onPhone < firstPage || confirmed > 0 && onPhone >= confirmed;
    }

    /**
     * @param known    how many workouts of this phone the server must have
     * @param waiting  how many changes of this phone are still on their way: the server may have them or not
     * @param onServer how many the server has in the same time
     */
    public static boolean agrees(int known, int waiting, long onServer) {
        return onServer >= known && onServer <= known + waiting;
    }
}
