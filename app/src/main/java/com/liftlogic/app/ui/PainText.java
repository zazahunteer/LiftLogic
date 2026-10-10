package com.liftlogic.app.ui;

import android.content.Context;
import android.text.TextUtils;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.PainGuide;
import com.liftlogic.app.core.model.BodyArea;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.readiness.ReadinessSnapshot;

import java.util.ArrayList;
import java.util.List;

/** The words about reported pain. They never name a cause: the app only knows where it hurts. */
public final class PainText {

    private PainText() {
    }

    public static String area(Context context, BodyArea area) {
        switch (area) {
            case NECK:
                return context.getString(R.string.area_neck);
            case SHOULDER:
                return context.getString(R.string.area_shoulder);
            case ELBOW:
                return context.getString(R.string.area_elbow);
            case WRIST:
                return context.getString(R.string.area_wrist);
            case LOWER_BACK:
                return context.getString(R.string.area_lower_back);
            case HIP:
                return context.getString(R.string.area_hip);
            case KNEE:
                return context.getString(R.string.area_knee);
            default:
                return context.getString(R.string.area_ankle);
        }
    }

    /** "knee, lower back" in the middle of a sentence. */
    public static String areas(Context context, List<BodyArea> areas) {
        List<String> names = new ArrayList<>();
        for (BodyArea area : areas) {
            names.add(area(context, area).toLowerCase(AppLanguage.locale()));
        }
        return TextUtils.join(", ", names);
    }

    /** What to do with a workout of these exercises. Always ends with when to see a doctor. */
    public static String advice(Context context, ReadinessSnapshot snapshot, List<String> exerciseIds) {
        String text;
        if (snapshot.painAreas.isEmpty()) {
            text = context.getString(R.string.pain_no_place);
        } else {
            List<String> names = new ArrayList<>();
            for (String id : exerciseIds) {
                Exercise exercise = ExerciseCatalog.byId(id);
                if (exercise != null && !PainGuide.loaded(exercise, snapshot.painAreas).isEmpty()) {
                    names.add(ExerciseWords.name(context, exercise));
                }
            }
            String areas = areas(context, snapshot.painAreas);
            text = names.isEmpty() ? context.getString(R.string.pain_nothing_marked, areas)
                    : context.getString(R.string.pain_marked, areas, TextUtils.join(", ", names));
        }
        return text + " " + context.getString(R.string.pain_doctor);
    }

    /** The mark on one exercise, or null when it does not load a painful place. */
    public static String mark(Context context, Exercise exercise, List<BodyArea> painful) {
        List<BodyArea> loaded = PainGuide.loaded(exercise, painful);
        return loaded.isEmpty() ? null : context.getString(R.string.pain_exercise, areas(context, loaded));
    }
}
