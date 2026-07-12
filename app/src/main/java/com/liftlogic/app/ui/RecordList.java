package com.liftlogic.app.ui;

import android.content.Intent;
import android.view.ViewGroup;

import androidx.annotation.Nullable;

import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.StrengthRecord;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.DataCallback;

import java.util.ArrayList;
import java.util.List;

/**
 * One list of records from two places: the results of workouts that beat an earlier one, and the lifts the user
 * typed. They stay apart in the data; a typed lift never becomes a workout, a set or volume.
 */
final class RecordList {
    private RecordList() {
    }

    /** One row of the list. */
    static final class Entry {
        final long day;
        private final BaseActivity activity;
        /** Null for an exercise this version does not know. */
        @Nullable
        private final Exercise exercise;
        private final String name;
        private final String result;
        private final String from;
        private final boolean typed;
        private final Intent target;

        private Entry(BaseActivity activity, Exercise exercise, String name, long day, String result, String from,
                      boolean typed, Intent target) {
            this.activity = activity;
            this.exercise = exercise;
            this.name = name;
            this.day = day;
            this.result = result;
            this.from = from;
            this.typed = typed;
            this.target = target;
        }

        boolean matches(String query) {
            return exercise == null || ExerciseWords.matches(activity, exercise, query);
        }

        /** @param full also says where a result of a workout comes from */
        void addTo(ViewGroup group, boolean full) {
            String source = full || typed ? from : null;
            Runnable open = () -> activity.startActivity(target);
            if (exercise == null) {
                Rows.add(group, 0, name, source == null ? result : result + "\n" + source, null, open);
            }
        }
    }

    /** All records of this phone, the newest first. */
    static List<Entry> all(BaseActivity activity) {
        List<Entry> entries = new ArrayList<>();
        entries.sort((first, second) -> Long.compare(second.day, first.day));
        return entries;
    }

    /** Asks the account for the typed records. The phone shows its copy meanwhile. */
    static void load(BaseActivity activity, Runnable done, @Nullable Runnable failed) {
        AppData.get().strength().load(new DataCallback<List<StrengthRecord>>() {
            @Override
            public void onSuccess(List<StrengthRecord> result) {
                if (!activity.isDestroyed()) {
                    done.run();
                }
            }

            @Override
            public void onError(Exception error) {
                if (!activity.isDestroyed() && failed != null) {
                    failed.run();
                }
            }
        });
    }
}
