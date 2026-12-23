package com.liftlogic.app.ui;

import android.content.Context;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.MuscleMap;
import com.liftlogic.app.core.engine.VolumeCalculator;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.MuscleRegion;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.ui.views.BodyMapView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** The picture of the body over the bars of {@link MuscleSets}, with its legend in words. The numbers are the same. */
final class MuscleBody {
    private static final String SQUARE = "\u25A0";
    /** Keeps a square and its word on one line. */
    private static final String NO_BREAK = "\u00A0";

    private final Context context;
    private final BodyMapView picture;
    private final TextView legend;
    private final LinearLayout card;

    /** Puts a card of its own over the card of the bars. */
    MuscleBody(Context context, View bars, Consumer<MuscleGroup> open) {
        this.context = context;
        ViewGroup barsCard = (ViewGroup) bars.getParent();
        ViewGroup page = (ViewGroup) barsCard.getParent();
        card = PageUi.column(context);
        card.setBackgroundResource(R.drawable.bg_group);
        int pad = context.getResources().getDimensionPixelSize(R.dimen.card_padding);
        card.setPadding(pad, pad, pad, pad);
        picture = new BodyMapView(context);
        picture.setContentDescription(context.getString(R.string.body_title));
        picture.setMuscleListener(open::accept);
        card.addView(picture, new LinearLayout.LayoutParams(-1, -2));
        legend = PageUi.text(context, "", R.style.Text_Caption);
        legend.setTextColor(context.getColor(R.color.text_secondary));
        legend.setGravity(Gravity.CENTER);
        legend.setPadding(0, PageUi.dp(context, 12), 0, 0);
        card.addView(legend);
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(-1, -2);
        place.bottomMargin = PageUi.dp(context, 12);
        page.addView(card, page.indexOfChild(barsCard), place);
    }

    /**
     * @param counts  the sets of every muscle, the numbers of the bars
     * @param trained the muscles that have a bar, in the order of the bars
     * @param weekly  true for one week, which has a target
     */
    void show(Map<MuscleGroup, Double> counts, List<MuscleGroup> trained, boolean weekly) {
        card.setVisibility(trained.isEmpty() ? View.GONE : View.VISIBLE);
        UserProfile profile = AppData.get().getProfile();
        List<MuscleGroup> order = new ArrayList<>(trained);
        for (MuscleGroup muscle : MuscleGroup.values()) {
            if (!order.contains(muscle)) {
                order.add(muscle);
            }
        }
        Map<MuscleGroup, String> spoken = new LinkedHashMap<>();
        for (MuscleGroup muscle : order) {
            String text = Labels.of(context, muscle) + ", " + sets(counts.get(muscle));
            VolumeCalculator.Target target = VolumeCalculator.targetFor(muscle, profile);
            spoken.put(muscle, weekly ? text + ", " + context.getString(R.string.rd_target_range, target.min, target.max)
                    : text);
        }
        picture.show(weekly ? MuscleMap.week(counts, profile) : MuscleMap.compared(counts), spoken);
        writeLegend(weekly);
    }

    private String sets(double count) {
        return count == Math.rint(count) ? Formats.count(context, R.plurals.planned_sets, (int) count)
                : context.getString(R.string.body_sets, ProgressText.oneDecimal(count));
    }

    private void writeLegend(boolean weekly) {
        SpannableStringBuilder text = new SpannableStringBuilder();
        if (weekly) {
            add(text, R.string.body_none_word, MuscleMap.Level.NONE);
            add(text, R.string.body_below_word, MuscleMap.Level.LITTLE, MuscleMap.Level.BELOW);
            add(text, R.string.body_enough_word, MuscleMap.Level.ENOUGH);
            add(text, R.string.body_much_word, MuscleMap.Level.MUCH);
        } else {
            add(text, R.string.body_less, MuscleMap.Level.LITTLE, MuscleMap.Level.BELOW);
            add(text, R.string.body_more, MuscleMap.Level.ENOUGH, MuscleMap.Level.MUCH);
        }
        legend.setText(text);
        // The squares are colours only. TalkBack reads the numbers from the picture and the bars.
        legend.setContentDescription(text.toString().replace(SQUARE, "").replace(NO_BREAK, " ").trim());
    }

    private void add(SpannableStringBuilder text, int word, MuscleMap.Level... levels) {
        text.append(text.length() == 0 ? "" : "   ");
        for (MuscleMap.Level level : levels) {
            text.append(SQUARE, new ForegroundColorSpan(context.getColor(BodyMapView.color(level))),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            text.append(NO_BREAK);
        }
        text.append(context.getString(word).replace(" ", NO_BREAK));
    }

    /** "Front 8 · Side 3 · Rear 2", or null for a muscle with one part and for one without sets. */
    @Nullable
    static String parts(Context context, MuscleGroup muscle, List<Workout> workouts) {
        String[] names = context.getResources().getStringArray(R.array.body_parts);
        Map<MuscleRegion, Double> sets = MuscleMap.regions(workouts);
        List<String> parts = new ArrayList<>();
        double all = 0;
        for (MuscleRegion region : MuscleRegion.values()) {
            if (region.getGroup() == muscle) {
                double count = sets.getOrDefault(region, 0.0);
                all += count;
                parts.add(names[region.ordinal()] + NO_BREAK + ProgressText.oneDecimal(count));
            }
        }
        return parts.size() < 2 || all == 0 ? null : TextUtils.join(" · ", parts);
    }
}
