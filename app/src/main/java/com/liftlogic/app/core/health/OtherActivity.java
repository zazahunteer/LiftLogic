package com.liftlogic.app.core.health;

import com.liftlogic.app.core.model.Workout;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * A run, a ride or another session that a different app stored in Health Connect. It is only shown in
 * History: it is never a {@link Workout}, so it can not touch records, the plan or the next weights.
 */
public final class OtherActivity {

    /** The kinds the app has words for. Everything else is OTHER and keeps the title of its app. */
    public enum Kind {
        RUN, WALK, HIKE, RIDE, SWIM, ROW, ELLIPTICAL, STAIRS, STRENGTH, INTERVALS, YOGA, PILATES, DANCE, BALL_GAME,
        RACKET_GAME, MARTIAL_ARTS, WINTER_SPORT, OTHER
    }

    public final String id;
    public final String origin;
    public final Kind kind;
    /** The title its app gave, or null. */
    public final String title;
    public final long startMillis;
    public final long endMillis;

    public OtherActivity(String id, String origin, Kind kind, String title, long startMillis, long endMillis) {
        this.id = id;
        this.origin = origin;
        this.kind = kind;
        this.title = title == null || title.trim().isEmpty() ? null : title.trim();
        this.startMillis = startMillis;
        this.endMillis = endMillis;
    }

    public int minutes() {
        return (int) Math.max(1, Math.round((endMillis - startMillis) / 60000.0));
    }

    /** True when a watch recorded the same gym visit: more than half of it lies inside the workout. */
    public boolean isSameAs(Workout workout) {
        long end = SharedWorkout.end(workout);
        long shared = Math.min(endMillis, end) - Math.max(startMillis, workout.getDateMillis());
        return kind != Kind.RUN && kind != Kind.RIDE && kind != Kind.SWIM
                && shared * 2 > endMillis - startMillis;
    }

    /**
     * What History lists, newest first: without the app's own shared workouts, without a second record of a
     * workout that is already in the list, and without the same activity from two apps.
     *
     * @param ownPackage the package of this app
     */
    public static List<OtherActivity> toShow(List<OtherActivity> all, List<Workout> workouts, String ownPackage) {
        List<OtherActivity> shown = new ArrayList<>();
        for (OtherActivity activity : all) {
            if (!activity.origin.equals(ownPackage) && activity.endMillis > activity.startMillis
                    && workouts.stream().noneMatch(w -> w.isFinished() && activity.isSameAs(w))
                    && shown.stream().noneMatch(activity::isCopyOf)) {
                shown.add(activity);
            }
        }
        shown.sort(Comparator.comparingLong((OtherActivity a) -> a.startMillis).reversed());
        return shown;
    }

    /** Two apps of one watch store the same run: the same kind, most of the time shared. */
    private boolean isCopyOf(OtherActivity other) {
        long shared = Math.min(endMillis, other.endMillis) - Math.max(startMillis, other.startMillis);
        long shorter = Math.min(endMillis - startMillis, other.endMillis - other.startMillis);
        return !origin.equals(other.origin) && kind == other.kind && shared * 2 > shorter;
    }
}
