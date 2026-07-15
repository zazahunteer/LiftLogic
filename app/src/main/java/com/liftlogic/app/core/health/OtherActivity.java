package com.liftlogic.app.core.health;

import com.liftlogic.app.core.model.Workout;

/**
 * A run, a ride or another session that a different app stored in Health Connect. It is only shown in
 * History: it is never a {@link Workout}, so it can not touch records, the plan or the next weights.
 */
public final class OtherActivity {

    /** The kinds the app has words for. Everything else is OTHER and keeps the title of its app. */
    public enum Kind {
OTHER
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
}
