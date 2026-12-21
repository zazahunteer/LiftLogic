package com.liftlogic.app.ui;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.liftlogic.app.R;
import com.liftlogic.app.core.insight.Insight;
import com.liftlogic.app.core.insight.InsightEngine;
import com.liftlogic.app.core.insight.InsightPrefs;
import com.liftlogic.app.core.readiness.ReadinessSnapshot;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.DayLog;
import com.liftlogic.app.data.ProgressFilters;
import com.liftlogic.app.data.body.BodyRepository;
import com.liftlogic.app.data.body.InsightPrefsStore;
import com.liftlogic.app.data.body.Insights;
import com.liftlogic.app.data.health.ReadinessLoader;

/**
 * The first tab. It answers one question first: what is the next step and how
 * do I take it. Under that: this week, and one row each for food, for how you
 * feel and, if the user wants it, for the body weight. Past workouts live in
 * Progress > History.
 */
public class TodayFragment extends Fragment {
    private static final long REST_TICK_MILLIS = 500;

    private final Handler restHandler = new Handler(Looper.getMainLooper());
    private final Runnable restTick = new Runnable() {
        @Override
        public void run() {
            hero.renderRest();
            restHandler.postDelayed(this, REST_TICK_MILLIS);
        }
    };

    private TodayHero hero;
    private TodayAdvice advice;
    private TodayWeek week;
    private TodayRows rows;
    private CrashQuestion crashes;
    private TodayFriends friends;
    private BodyRepository observedBody;
    /** Body readings load in the background; the rows are drawn again when they arrive. */
    private final Runnable bodyChanged = () -> {
        if (getView() != null && !isHidden()) {
            rows.render();
        }
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_today, container, false);
        hero = new TodayHero(this, view);
        advice = new TodayAdvice(this, view);
        week = new TodayWeek((BaseActivity) requireActivity(), view.findViewById(R.id.weekSummary),
                view.findViewById(R.id.weekStrip), this::openHistory);
        rows = new TodayRows(this, view.findViewById(R.id.dailyGroup));
        crashes = new CrashQuestion((BaseActivity) requireActivity());
        PlanPause.listenAgain((BaseActivity) requireActivity(), this::render);
        friends = new TodayFriends(this, view.findViewById(R.id.friendsLine));
        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        observedBody = BodyRepository.get(requireContext());
        if (observedBody != null) {
            observedBody.observe(bodyChanged);
        }
        if (!isHidden()) {
            refresh();
            restHandler.post(restTick);
        }
    }

    @Override
    public void onPause() {
        restHandler.removeCallbacks(restTick);
        friends.stop();
        if (observedBody != null) {
            observedBody.unobserve(bodyChanged);
            observedBody = null;
        }
        super.onPause();
    }

    /** The tab was switched to or away from. Hidden tabs stay alive, so this is the "resume". */
    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        restHandler.removeCallbacks(restTick);
        if (hidden) {
            friends.stop();
        } else if (isResumed()) {
            refresh();
            restHandler.post(restTick);
        }
    }

    private void refresh() {
        ((HeaderHost) requireActivity()).setHeader(getString(R.string.tab_today), Formats.today());
        // First the answer from what is already in memory, then again when the watch data arrives.
        ReadinessLoader.compute(AppData.get(), System.currentTimeMillis());
        // Keeps the shown number with the day (saved only when it changed), also after a
        // check-in made on the full-height check-in screen.
        saveReadinessOfToday();
        render();
    }

    /**
     * Keeps the number of today with the day, so the history shows what the
     * user really saw, also after the formula changes. Saved only when it changed.
     */
    private void saveReadinessOfToday() {
        AppData data = AppData.get();
        ReadinessSnapshot snapshot = data.getReadiness();
        if (!snapshot.showScore) {
            return;
        }
        DayLog day = data.days().today();
        if (day.getReadinessRaw() == null || Math.abs(day.getReadinessRaw() - snapshot.rawScore) > 0.5) {
            day.setReadinessRaw(snapshot.rawScore);
            day.setReadinessCoverage(snapshot.coverage);
            day.setReadinessAlgorithm(snapshot.algorithm);
            day.setReadinessAsOf(snapshot.asOfMillis);
            data.days().save(day);
        }
    }

    /** Draws everything from the data in memory. */
    void render() {
        if (getView() == null) {
            return;
        }
        hero.render();
        // One piece of advice at most: how you feel today comes before what the app noticed.
        boolean advised = advice.render(AppData.get().getReadiness());
        renderInsight(!advised);
        week.render();
        rows.render();
        friends.start();
        crashes.askIfNeeded();
    }

    /** At most one insight, below the training action. It stays for the day and then rests if ignored. */
    private void renderInsight(boolean free) {
        LinearLayout holder = getView().findViewById(R.id.insightLink);
        holder.removeAllViews();
        if (!free || AppData.get().activeWorkout() != null) {
            holder.setVisibility(View.GONE); // during a workout the Resume action needs the space
            return;
        }
        BaseActivity activity = (BaseActivity) requireActivity();
        InsightPrefs prefs = InsightPrefsStore.load(activity);
        Insight insight = InsightEngine.forToday(
                Insights.input(activity,
                        InsightEngine.Screen.TODAY), prefs);
        InsightPrefsStore.save(activity, prefs);
        if (insight == null) {
            holder.setVisibility(View.GONE);
            return;
        }
        holder.setVisibility(View.VISIBLE);
        holder.addView(InsightViews.card(activity, insight, this::render));
    }

    /** Progress > History at one day. */
    private void openHistory(long day) {
        new ProgressFilters(requireContext()).openHistory(day);
        ((HeaderHost) requireActivity()).selectTab(R.id.nav_progress);
    }
}
