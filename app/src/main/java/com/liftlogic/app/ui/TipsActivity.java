package com.liftlogic.app.ui;

import android.content.Context;
import android.widget.LinearLayout;

import com.liftlogic.app.R;
import com.liftlogic.app.core.insight.Insight;
import com.liftlogic.app.core.insight.InsightPrefs;
import com.liftlogic.app.data.body.InsightPrefsStore;

import java.util.ArrayList;

/** The small tips on Today and in Coach: which topics are hidden and how a tip is counted. */
public class TipsActivity extends PageActivity {

    @Override
    int title() {
        return R.string.tips_title;
    }

    @Override
    void draw(LinearLayout content) {
        InsightPrefs prefs = InsightPrefsStore.load(this);
        content.addView(PageUi.text(this, getString(R.string.insights_intro), R.style.Text_Secondary));
        if (!prefs.hidden.isEmpty()) {
            LinearLayout group = Rows.group(content);
            for (Insight.Topic topic : new ArrayList<>(prefs.hidden)) {
                Rows.add(group, 0, getString(R.string.bx_show_topic, InsightViews.topic(this, topic)), null, null,
                        () -> {
                            prefs.show(topic);
                            InsightPrefsStore.save(this, prefs);
                            redraw();
                        });
            }
        }
        if (!prefs.isUntouched()) {
            content.addView(PageUi.action(this, getString(R.string.bx_insights_reset), false, () -> {
                prefs.reset();
                InsightPrefsStore.save(this, prefs);
                showMessage(R.string.bx_insights_reset_done);
                redraw();
            }));
        }
        LinearLayout rules = PageUi.column(this);
        for (int rule : new int[]{R.string.bx_rule_weekly, R.string.bx_rule_median, R.string.bx_rule_food}) {
            rules.addView(PageUi.text(this, getString(rule), R.style.Text_Secondary));
        }
        ExerciseContent.addDisclosure(content, getString(R.string.insights_how), rules);
    }

    /** "All on", or how many topics are hidden. */
    static String state(Context context) {
        int hidden = InsightPrefsStore.load(context).hidden.size();
        return hidden == 0 ? context.getString(R.string.tips_all_on)
                : context.getResources().getQuantityString(R.plurals.tips_hidden, hidden, hidden);
    }
}
