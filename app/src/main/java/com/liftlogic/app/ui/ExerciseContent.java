package com.liftlogic.app.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.view.ViewCompat;

import com.google.android.material.chip.ChipGroup;

import com.liftlogic.app.R;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseInfo;
import com.liftlogic.app.core.model.ExerciseLibrary;
import com.liftlogic.app.core.model.ExerciseTexts;
import com.liftlogic.app.core.model.MuscleRegion;
import com.liftlogic.app.data.ExerciseMedia;

import java.util.ArrayList;
import java.util.List;

/**
 * Builds the one representation of an exercise that Plan, the library, replacement
 * previews, the technique sheet and exercise details all share: the pictures, the steps,
 * the muscles and what lies under "More about technique". Each screen adds its
 * own actions around it; this class never changes any data.
 */
public final class ExerciseContent {

    private static final int MUSCLE_DP = 76;
    private static final int MUSCLE_GAP_DP = 8;

    private ExerciseContent() {
    }

    /** The demonstration stage (see {@link MediaStage}), already added to the parent. */
    public static MediaStage addStage(ViewGroup parent, Exercise exercise) {
        return addStage(parent, exercise, false);
    }

    public static MediaStage addStage(ViewGroup parent, Exercise exercise, boolean compact) {
        MediaStage stage = new MediaStage(parent.getContext(), exercise, compact);
        parent.addView(stage, new LinearLayout.LayoutParams(-1, -2));
        return stage;
    }

    /** Two to four short numbered steps. A step that belongs to a phase starts with its keyword. */
    public static void addSteps(ViewGroup parent, Exercise exercise) {
        Context context = parent.getContext();
        ExerciseTexts.Entry words = ExerciseWords.of(context, exercise);
        if (words == null) {
            return;
        }
        Rows.section(parent, context.getString(R.string.gx_how_to));
        for (int i = 0; i < words.steps.size(); i++) {
            parent.addView(step(context, i + 1, words.steps.get(i)));
        }
    }

    private static View step(Context context, int number, ExerciseTexts.Step step) {
        LinearLayout line = new LinearLayout(context);
        line.setPadding(0, PageUi.dp(context, 4), 0, PageUi.dp(context, 4));
        TextView count = new TextView(context);
        count.setTextAppearance(R.style.Text_Title);
        count.setText(String.valueOf(number));
        // The number grows with the text size, so its column does too.
        count.setMinWidth(PageUi.dp(context, 24));
        line.addView(count);
        SpannableStringBuilder words = new SpannableStringBuilder();
        if (step.label != null) {
            words.append(step.label, new StyleSpan(Typeface.BOLD), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE).append(". ");
        }
        words.append(step.text);
        TextView direction = new TextView(context);
        direction.setTextAppearance(R.style.Text_Body);
        direction.setTextColor(context.getColor(R.color.text));
        direction.setText(words);
        line.addView(direction, new LinearLayout.LayoutParams(0, -2, 1));
        line.setContentDescription(number + ". " + words);
        line.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        count.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        direction.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return line;
    }

    /**
     * Closed by default: what changes the emphasis, the facts of the exercise, what the content
     * is based on and its review status. Only real content goes here.
     */
    public static void addNotes(ViewGroup parent, Exercise exercise) {
        Context context = parent.getContext();
        ExerciseTexts.Entry words = ExerciseWords.of(context, exercise);
        LinearLayout body = PageUi.column(context);
        if (words != null && words.note != null) {
            body.addView(PageUi.text(context, words.note, R.style.Text_Body));
        }
        addFacts(body, exercise);
        TextView basis = PageUi.text(context, context.getString(R.string.ux_technique_basis), R.style.Text_Title);
        body.addView(basis);
        body.addView(PageUi.text(context, context.getString(R.string.gx_evidence_body), R.style.Text_Secondary));
        body.addView(PageUi.text(context, context.getString(R.string.gx_content_pending), R.style.Text_Secondary));
        TextView sources = PageUi.text(context, context.getString(R.string.gx_sources), R.style.Text_Title);
        body.addView(sources);
        body.addView(PageUi.text(context, context.getString(R.string.gx_source_acsm), R.style.Text_Caption));
        body.addView(PageUi.text(context, context.getString(R.string.gx_source_emg), R.style.Text_Caption));
        body.addView(PageUi.text(context, context.getString(R.string.gx_source_note), R.style.Text_Caption));
        addDisclosure(parent, context.getString(R.string.ux_more_technique), body);
    }

    /** A 48 dp row with a chevron that opens and closes the content under it. */
    static View addDisclosure(ViewGroup parent, String title, View body) {
        return addDisclosure(parent, title, body, false);
    }

    static View addDisclosure(ViewGroup parent, String title, View body, boolean startOpen) {
        Context context = parent.getContext();
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setMinimumHeight(context.getResources().getDimensionPixelSize(R.dimen.touch_target));
        header.setBackgroundResource(PageUi.ripple(context));
        header.setClickable(true);
        header.setFocusable(true);
        TextView name = new TextView(context);
        name.setTextAppearance(R.style.Text_Title);
        name.setText(title);
        header.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        ImageView chevron = new ImageView(context);
        chevron.setImageResource(R.drawable.ic_expand_more);
        chevron.setColorFilter(context.getColor(R.color.text_secondary));
        chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        int icon = PageUi.dp(context, 24);
        header.addView(chevron, new LinearLayout.LayoutParams(icon, icon));
        LinearLayout.LayoutParams headerParams = new LinearLayout.LayoutParams(-1, -2);
        headerParams.topMargin = PageUi.dp(context, 16);
        parent.addView(header, headerParams);
        body.setVisibility(startOpen ? View.VISIBLE : View.GONE);
        parent.addView(body, new LinearLayout.LayoutParams(-1, -2));
        Runnable sync = () -> {
            boolean open = body.getVisibility() == View.VISIBLE;
            chevron.setRotation(open ? 180 : 0);
            ViewCompat.setStateDescription(header, context.getString(open ? R.string.gx_expanded : R.string.gx_collapsed));
        };
        header.setOnClickListener(view -> {
            body.setVisibility(body.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
            sync.run();
        });
        sync.run();
        return header;
    }

    /** The muscles as small pictures: first the main ones, then those that help. The words carry the meaning. */
    public static void addMuscles(ViewGroup parent, Exercise exercise) {
        Context context = parent.getContext();
        ExerciseInfo info = ExerciseLibrary.of(exercise.getId());
        if (info == null) {
            return;
        }
        Rows.section(parent, context.getString(R.string.gx_muscles));
        ChipGroup tiles = new ChipGroup(context);
        tiles.setChipSpacing(PageUi.dp(context, MUSCLE_GAP_DP));
        for (MuscleRegion region : info.getPrimary()) {
            tiles.addView(muscle(context, region, R.string.ux_muscle_main));
        }
        for (MuscleRegion region : info.getSecondary()) {
            tiles.addView(muscle(context, region, R.string.ux_muscle_helps));
        }
        parent.addView(tiles, new LinearLayout.LayoutParams(-1, -2));
        if (info.unilateral) {
            parent.addView(PageUi.text(context, context.getString(R.string.technique_each_side), R.style.Text_Secondary));
        }
    }

    private static View muscle(Context context, MuscleRegion region, int role) {
        LinearLayout column = PageUi.column(context);
        int side = PageUi.dp(context, MUSCLE_DP);
        Bitmap drawn = ExerciseMedia.muscle(context, region, side);
        if (drawn != null) {
            ImageView picture = new ImageView(context);
            picture.setBackgroundResource(R.drawable.bg_media_tile);
            picture.setClipToOutline(true);
            picture.setPadding(PageUi.dp(context, 4), PageUi.dp(context, 4), PageUi.dp(context, 4), PageUi.dp(context, 4));
            picture.setImageBitmap(drawn);
            column.addView(picture, new LinearLayout.LayoutParams(-1, side));
        }
        TextView name = PageUi.text(context, Labels.of(context, region), R.style.Text_Caption);
        name.setTextColor(context.getColor(R.color.text));
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, PageUi.dp(context, 6), 0, 0);
        column.addView(name);
        TextView help = PageUi.text(context, context.getString(role), R.style.Text_Caption);
        help.setGravity(Gravity.CENTER);
        help.setPadding(0, 0, 0, 0);
        column.addView(help);
        column.setLayoutParams(new ViewGroup.MarginLayoutParams(side, -2));
        column.setContentDescription(name.getText() + ", " + help.getText());
        return column;
    }

    /** Movement, equipment, how the load is logged and the default range. */
    private static void addFacts(ViewGroup parent, Exercise exercise) {
        Context context = parent.getContext();
        ExerciseInfo info = ExerciseLibrary.of(exercise.getId());
        LinearLayout group = Rows.group(parent);
        if (info != null) {
            Rows.add(group, 0, context.getString(R.string.gx_pattern), null, Labels.of(context, info.pattern), null);
        }
        Rows.add(group, 0, context.getString(R.string.gx_equipment), null, Labels.of(context, exercise.getEquipment()), null);
        if (info != null) {
            Rows.add(group, 0, context.getString(R.string.gx_load_logged), Labels.of(context, info.load), null, null);
            if (info.unilateral) {
                Rows.add(group, 0, context.getString(R.string.gx_one_side), null, null, null);
            }
        }
        Rows.add(group, 0, context.getString(R.string.gx_rep_range), null,
                context.getString(R.string.gx_rep_range_value, exercise.getMinReps(), exercise.getMaxReps()), null);
    }

    /** "Chest · Dumbbells": the main target and the exact equipment, from the catalog data. */
    public static String meta(Context context, Exercise exercise) {
        ExerciseInfo info = ExerciseLibrary.of(exercise.getId());
        String target = info != null && !info.getPrimary().isEmpty() ? Labels.of(context, info.getPrimary().get(0))
                : Labels.of(context, exercise.getPrimary());
        return context.getString(R.string.exercise_details, target, Labels.of(context, exercise.getEquipment()));
    }

    static String names(List<MuscleRegion> regions, Context context) {
        List<String> labels = new ArrayList<>();
        for (MuscleRegion region : regions) {
            labels.add(Labels.of(context, region));
        }
        return TextUtils.join(", ", labels);
    }
}
