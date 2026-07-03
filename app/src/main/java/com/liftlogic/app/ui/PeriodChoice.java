package com.liftlogic.app.ui;

import android.content.Context;
import android.widget.Button;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.ProgressAnalytics.Period;
import com.liftlogic.app.data.ProgressFilters;

import java.util.Arrays;
import java.util.function.Consumer;

/** The small button that says the period of a chart. A tap opens the four choices. */
final class PeriodChoice {
    private static final int[] NAMES = {R.string.period_4w_spoken, R.string.period_12w_spoken,
            R.string.period_1y_spoken, R.string.period_all_spoken};

    private PeriodChoice() {
    }

    static String name(Context context, Period period) {
        return context.getString(NAMES[period.ordinal()]);
    }

    /** All charts of training share one period. */
    static void bind(Button button, ProgressFilters filters, Runnable changed) {
        bind(button, filters.period(), period -> {
            filters.period(period);
            changed.run();
        });
    }

    static void bind(Button button, Period current, Consumer<Period> chosen) {
        Context context = button.getContext();
        String now = name(context, current);
        button.setText(now);
        button.setContentDescription(context.getString(R.string.period_choose, now));
        button.setOnClickListener(view -> ChoiceSheet.show(context, context.getString(R.string.period_title), null,
                Arrays.stream(Period.values()).map(period -> name(context, period)).toArray(String[]::new), null,
                current.ordinal(), 0, choice -> chosen.accept(Period.values()[choice])));
    }
}
