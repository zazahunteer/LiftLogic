package com.liftlogic.app.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.ExerciseFit;
import com.liftlogic.app.core.model.Equipment;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseInfo;
import com.liftlogic.app.core.model.ExerciseLibrary;
import com.liftlogic.app.data.ExerciseMedia;

/**
 * One exercise row, the same in the library and among replacement candidates: the picture
 * (or the pictogram of the equipment when the file is missing), the exact name, equipment and
 * primary targets, and an optional rating that always names its context.
 */
public final class ExerciseRows {

    private static final int THUMB_DP = 52;

    private ExerciseRows() {
    }

    public static View create(ViewGroup parent, Exercise exercise, CharSequence rating, Runnable onClick) {
        Context context = parent.getContext();
        View row = LayoutInflater.from(context).inflate(R.layout.item_exercise_choice, parent, false);
        bind(row, exercise, rating);
        row.setOnClickListener(view -> onClick.run());
        return row;
    }

    /**
     * A row with its own second line, for a plan day, a workout or a record.
     * @param end the sign at the end of the row, or 0 for none
     */
    static View add(ViewGroup parent, Exercise exercise, CharSequence line, int end, Runnable onClick) {
        return add(parent, exercise, line, null, end, onClick);
    }

    /** @param remark a quiet third line, or null */
    static View add(ViewGroup parent, Exercise exercise, CharSequence line, CharSequence remark, int end,
                    Runnable onClick) {
        View row = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_exercise_choice, parent, false);
        bind(row, exercise, line, remark, end);
        row.setOnClickListener(view -> onClick.run());
        parent.addView(row);
        return row;
    }

    /** @param remark a quiet third line, or null */
    static void bind(View row, Exercise exercise, CharSequence line, CharSequence remark, int end) {
        bind(row, exercise, remark);
        ((TextView) row.findViewById(R.id.choiceMeta)).setText(line);
        ImageView sign = row.findViewById(R.id.choiceEnd);
        sign.setVisibility(end == 0 ? View.GONE : View.VISIBLE);
        if (end != 0) {
            sign.setImageResource(end);
        }
    }

    /** Fills a row made from item_exercise_choice; the library's list reuses rows with it. */
    public static void bind(View row, Exercise exercise, CharSequence rating) {
        Context context = row.getContext();
        ((TextView) row.findViewById(R.id.choiceName)).setText(ExerciseWords.title(context, exercise));
        ((TextView) row.findViewById(R.id.choiceMeta)).setText(meta(context, exercise));
        TextView ratingView = row.findViewById(R.id.choiceRating);
        ratingView.setVisibility(rating == null ? View.GONE : View.VISIBLE);
        ratingView.setText(rating);
        picture(row.findViewById(R.id.choiceThumb), exercise);
    }

    /** The small picture of an exercise, the same in every list: the photo, or the pictogram of its equipment. */
    static void picture(ImageView image, Exercise exercise) {
        Context context = image.getContext();
        image.setBackgroundResource(R.drawable.bg_media_tile);
        image.setClipToOutline(true);
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        Bitmap thumb = ExerciseMedia.thumbnail(context, exercise.getId(), PageUi.dp(context, THUMB_DP));
        if (thumb != null) {
            image.clearColorFilter();
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setImageBitmap(thumb);
        } else {
            image.setScaleType(ImageView.ScaleType.CENTER);
            image.setImageResource(pictogram(exercise.getEquipment()));
            image.setColorFilter(context.getColor(R.color.text_muted));
        }
    }

    /** The quiet pictogram of a piece of equipment, the same size as a still. */
    public static int pictogram(Equipment equipment) {
        switch (equipment) {
            case BARBELL:
                return R.drawable.ic_eq_barbell;
            case DUMBBELLS:
                return R.drawable.ic_eq_dumbbell;
            case CABLE:
                return R.drawable.ic_eq_cable;
            case MACHINES:
                return R.drawable.ic_eq_machine;
            case PULLUP_BAR:
                return R.drawable.ic_eq_pullup_bar;
            case DIP_BARS:
                return R.drawable.ic_eq_dip_bars;
            case KETTLEBELL:
                return R.drawable.ic_eq_kettlebell;
            case BANDS:
                return R.drawable.ic_eq_bands;
            default:
                return R.drawable.ic_eq_bodyweight;
        }
    }

    /** "Dumbbells · Quads, Glutes", or the user's own exercise. */
    public static String meta(Context context, Exercise exercise) {
        ExerciseInfo info = ExerciseLibrary.of(exercise.getId());
        if (info == null) {
            return Labels.of(context, exercise.getEquipment()) + " · " + context.getString(R.string.gx_own_exercise);
        }
        return Labels.of(context, exercise.getEquipment()) + " · " + ExerciseContent.names(info.getPrimary(), context);
    }

    public static String label(Context context, ExerciseFit.Label label) {
        switch (label) {
            case STRONG_MATCH:
                return context.getString(R.string.gx_strong_match);
            case CLOSE_MATCH:
                return context.getString(R.string.gx_close_match);
            default:
                return context.getString(R.string.gx_different_pattern);
        }
    }

    public static String goalFit(Context context, ExerciseFit.GoalFit fit) {
        switch (fit) {
            case STRONG_FIT:
                return context.getString(R.string.gx_strong_fit);
            case GOOD_FIT:
                return context.getString(R.string.gx_good_fit);
            default:
                return context.getString(R.string.gx_situational);
        }
    }

    /** "Strong match · Same knee-dominant squat pattern", the label with its first reason or difference. */
    public static String candidateLine(Context context, ExerciseFit.Candidate candidate) {
        ExerciseFit.Note reason = !candidate.reasons.isEmpty() ? candidate.reasons.get(0)
                : !candidate.differences.isEmpty() ? candidate.differences.get(0) : null;
        String label = label(context, candidate.label);
        return reason == null ? label : context.getString(R.string.gx_rating_line, label, Labels.of(context, reason));
    }
}
