package com.liftlogic.app.ui;

import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.view.ViewCompat;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;

import com.liftlogic.app.R;
import com.liftlogic.app.core.body.BodyMetric;
import com.liftlogic.app.core.insight.Insight;
import com.liftlogic.app.core.insight.InsightPrefs;
import com.liftlogic.app.data.ProgressFilters;
import com.liftlogic.app.data.body.InsightPrefsStore;

import java.time.LocalDate;

/**
 * Draws one insight in words, and its "Why am I seeing this?" sheet with the
 * real period, coverage, source and rule, plus the feedback controls.
 * Text only; colors never carry the meaning, and no change of body weight is
 * drawn as good or bad.
 */
public final class InsightViews {

    private InsightViews() {
    }

    public static String title(Context c, Insight insight) {
        switch (insight.kind) {
            case WEIGHT_WEEK_CHANGE:
                return c.getString(R.string.bx_in_weight_title, BodyText.value(c, BodyMetric.WEIGHT, insight.value));
            case SLEEP_VS_USUAL:
                return c.getString(R.string.bx_in_sleep_title, BodyText.duration(c, insight.value),
                        BodyText.duration(c, insight.reference));
            case SHORT_NIGHTS:
                return Formats.count(c, R.plurals.bx_in_short_title, insight.secondaryCoverage);
            case LOW_ENERGY_USUAL_SLEEP:
                return c.getString(R.string.bx_in_low_energy_title);
            case FOOD_AVERAGE_VS_TARGET:
                return c.getString(R.string.bx_in_food_title, c.getString("g".equals(insight.unit)
                        ? R.string.bx_label_protein : R.string.bx_label_energy), amount(insight.value, insight.unit));
            default:
                return c.getString(R.string.bx_in_food_needs_title);
        }
    }

    public static String text(Context c, Insight insight) {
        switch (insight.kind) {
            case WEIGHT_WEEK_CHANGE:
                return c.getString(R.string.bx_in_weight_text, BodyText.change(c, BodyMetric.WEIGHT, insight.change()),
                        insight.coverageDays, BodyText.value(c, BodyMetric.WEIGHT, insight.reference),
                        insight.secondaryCoverage);
            case SLEEP_VS_USUAL:
                return c.getString(R.string.bx_in_sleep_text, insight.coverageDays, source(c, insight.source));
            case SHORT_NIGHTS:
                return c.getString(R.string.bx_in_short_text, BodyText.duration(c, insight.reference),
                        insight.coverageDays);
            case LOW_ENERGY_USUAL_SLEEP:
                return c.getString(R.string.bx_in_low_energy_text, insight.secondaryCoverage,
                        BodyText.duration(c, insight.value), BodyText.duration(c, insight.reference));
            case FOOD_AVERAGE_VS_TARGET:
                return c.getString(R.string.bx_in_food_text, insight.coverageDays,
                        amount(insight.reference, insight.unit));
            default:
                return c.getString(R.string.bx_in_food_needs_text, insight.coverageDays, insight.secondaryCoverage);
        }
    }

    public static String rule(Context c, Insight.Rule rule) {
        switch (rule) {
            case WEEKLY_MEANS_3_OF_7:
                return c.getString(R.string.bx_rule_weekly);
            case MEDIAN_7_OF_28:
                return c.getString(R.string.bx_rule_median);
            case SHORT_NIGHTS_3:
                return c.getString(R.string.bx_rule_short);
            case SELF_REPORT_FIRST:
                return c.getString(R.string.bx_rule_self_report);
            case COMPLETE_DAYS_4_OF_7:
                return c.getString(R.string.bx_rule_food);
            default:
                return c.getString(R.string.bx_rule_food_needs);
        }
    }

    public static int actionLabel(Insight.Action action) {
        switch (action) {
            case OPEN_BODY:
                return R.string.bx_action_body;
            case OPEN_FOOD:
                return R.string.bx_action_food;
            case OPEN_CHECK_IN:
                return R.string.bx_action_check_in;
            default:
                return 0;
        }
    }

    public static String topic(Context c, Insight.Topic topic) {
        switch (topic) {
            case BODY_WEIGHT:
                return c.getString(R.string.bx_topic_body_weight);
            case SLEEP:
                return c.getString(R.string.bx_topic_sleep);
            case RECOVERY:
                return c.getString(R.string.bx_topic_recovery);
            case FOOD:
                return c.getString(R.string.bx_topic_food);
            default:
                return c.getString(R.string.bx_topic_training);
        }
    }

    static String source(Context c, String source) {
        if (source == null || "mixed".equals(source)) {
            return c.getString(R.string.bx_any_source);
        }
        return "manual".equals(source) ? c.getString(R.string.bx_source_manual) : NutritionText.source(c, source);
    }

    private static String amount(Double value, String unit) {
        return value == null ? "" : Math.round(value) + " " + unit;
    }

    /** Opens what the insight's button stands for. Nothing is changed by itself. */
    public static void act(BaseActivity activity, Insight insight) {
        InsightPrefs prefs = InsightPrefsStore.load(activity);
        prefs.markUseful(insight.topic, insight.id());
        InsightPrefsStore.save(activity, prefs);
        switch (insight.action) {
            case OPEN_FOOD:
                activity.startActivity(new Intent(activity, NutritionActivity.class));
                break;
            case OPEN_CHECK_IN:
                activity.startActivity(new Intent(activity, CheckInActivity.class));
                break;
            case OPEN_BODY:
                if (activity instanceof HeaderHost) {
                    new ProgressFilters(activity).place(ProgressFilters.PLACE_BODY);
                    ((HeaderHost) activity).selectTab(R.id.nav_progress);
                }
                break;
            default:
                break;
        }
    }

    /** "Why am I seeing this?": the facts, then Useful / Less like this / Hide this topic / Dismiss. */
    public static void explain(BaseActivity activity, Insight insight, Runnable changed) {
        LinearLayout sheet = PageUi.column(activity);
        int margin = activity.getResources().getDimensionPixelSize(R.dimen.screen_margin);
        sheet.setPadding(margin, 0, margin, PageUi.dp(activity, 24));
        TextView heading = PageUi.text(activity, title(activity, insight), R.style.Text_Feature);
        ViewCompat.setAccessibilityHeading(heading, true);
        sheet.addView(heading);
        sheet.addView(PageUi.text(activity, activity.getString(R.string.bx_insight_period,
                BodyText.day(insight.fromDay), BodyText.day(insight.toDay)), R.style.Text_Body));
        sheet.addView(PageUi.text(activity, activity.getString(R.string.bx_insight_coverage, insight.coverageDays,
                insight.periodDays), R.style.Text_Body));
        sheet.addView(PageUi.text(activity, activity.getString(R.string.bx_insight_source,
                source(activity, insight.source)), R.style.Text_Body));
        sheet.addView(PageUi.text(activity, activity.getString(R.string.bx_insight_rule,
                rule(activity, insight.rule)), R.style.Text_Secondary));
        BottomSheetDialog[] dialog = new BottomSheetDialog[1];
        long today = LocalDate.now().toEpochDay();
        sheet.addView(PageUi.action(activity, activity.getString(R.string.bx_useful), false, () -> {
            InsightPrefs prefs = InsightPrefsStore.load(activity);
            prefs.markUseful(insight.topic, insight.id());
            InsightPrefsStore.save(activity, prefs);
            dialog[0].dismiss();
            Feedback.show(activity, Feedback.Kind.SAVED, R.string.bx_insight_thanks);
        }));
        sheet.addView(PageUi.action(activity, activity.getString(R.string.bx_less_like_this), false, () -> {
            InsightPrefs prefs = InsightPrefsStore.load(activity);
            prefs.lessLikeThis(insight.topic, insight.id(), today);
            InsightPrefsStore.save(activity, prefs);
            dialog[0].dismiss();
            changed.run();
            Feedback.show(activity, Feedback.Kind.SAVED, R.string.bx_insight_dismissed);
        }));
        sheet.addView(PageUi.action(activity, activity.getString(R.string.bx_hide_topic), false, () -> {
            InsightPrefs prefs = InsightPrefsStore.load(activity);
            prefs.hide(insight.topic);
            InsightPrefsStore.save(activity, prefs);
            dialog[0].dismiss();
            changed.run();
            Feedback.show(activity, Feedback.Kind.SAVED, R.string.bx_insight_hidden);
        }));
        sheet.addView(PageUi.action(activity, activity.getString(R.string.bx_dismiss), false, () -> {
            InsightPrefs prefs = InsightPrefsStore.load(activity);
            prefs.dismiss(insight.id(), today);
            InsightPrefsStore.save(activity, prefs);
            dialog[0].dismiss();
            changed.run();
            Feedback.show(activity, Feedback.Kind.SAVED, R.string.bx_insight_dismissed);
        }));
        dialog[0] = Sheets.show(activity, sheet, null);
    }

    /** A quiet block: title, one line, the action and the "why" link. */
    public static View card(BaseActivity activity, Insight insight, Runnable changed) {
        LinearLayout block = PageUi.column(activity);
        block.setBackgroundResource(R.drawable.bg_group);
        int pad = activity.getResources().getDimensionPixelSize(R.dimen.card_padding);
        block.setPadding(pad, pad / 2, pad, pad / 2);
        block.addView(PageUi.text(activity, title(activity, insight), R.style.Text_CardTitle));
        block.addView(PageUi.text(activity, text(activity, insight), R.style.Text_Secondary));
        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        // The words of the first button start where the text above them starts.
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMarginStart(-PageUi.dp(activity, 12));
        int label = actionLabel(insight.action);
        if (label != 0) {
            MaterialButton act = new MaterialButton(activity, null,
                    androidx.appcompat.R.attr.borderlessButtonStyle);
            act.setText(label);
            act.setOnClickListener(view -> act(activity, insight));
            actions.addView(act);
        }
        MaterialButton why = new MaterialButton(activity, null,
                androidx.appcompat.R.attr.borderlessButtonStyle);
        why.setText(R.string.bx_why);
        why.setTextColor(activity.getColor(R.color.text_secondary));
        why.setOnClickListener(view -> explain(activity, insight, changed));
        actions.addView(why);
        block.addView(actions, params);
        return block;
    }
}
