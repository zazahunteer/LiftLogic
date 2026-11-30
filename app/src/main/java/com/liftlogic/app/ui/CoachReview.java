package com.liftlogic.app.ui;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.WeeklyStats;
import com.liftlogic.app.core.insight.Insight;
import com.liftlogic.app.core.insight.InsightEngine;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.ai.AiError;
import com.liftlogic.app.data.ai.AiResult;
import com.liftlogic.app.data.ai.AiSession;
import com.liftlogic.app.data.ai.AiState;
import com.liftlogic.app.data.ai.CoachContext;
import com.liftlogic.app.data.ai.CoachPacket;
import com.liftlogic.app.data.ai.CoachPrompts;
import com.liftlogic.app.data.ai.CoachReport;
import com.liftlogic.app.data.ai.CoachRouter;
import com.liftlogic.app.data.ai.QuestionTopics;
import com.liftlogic.app.data.ai.SharePolicy;
import com.liftlogic.app.data.body.InsightPrefsStore;
import com.liftlogic.app.data.body.Insights;

import java.util.List;
import java.util.stream.Collectors;

/** The review of the week, with suggestions the user can accept. The numbers come from the app itself. */
final class CoachReview {
    private static final int LOCAL_CARDS = 2;

    private final CoachFragment coach;
    private final AiSession session;
    private final TextView weekSummary;
    private final TextView reportText;
    private final View progress;
    private final CoachSuggestions suggestions;
    private final ViewGroup localInsights;
    private final View disclaimer;
    private final Button refresh;
    private final View wholeReview;
    private final Button consent;
    private WeeklyStats stats;
    private long today;
    private boolean started;
    private boolean running;
    private CoachRouter.Handle handle;
    private SentData answered;

    CoachReview(CoachFragment coach, AiSession session, View root) {
        this.coach = coach;
        this.session = session;
        weekSummary = root.findViewById(R.id.weekSummary);
        reportText = root.findViewById(R.id.reportText);
        progress = root.findViewById(R.id.reportProgress);
        suggestions = new CoachSuggestions(coach, session.store(), root.findViewById(R.id.suggestions));
        localInsights = root.findViewById(R.id.localInsights);
        disclaimer = root.findViewById(R.id.coachDisclaimer);
        refresh = root.findViewById(R.id.refreshReport);
        consent = root.findViewById(R.id.consentReview);
        wholeReview = root.findViewById(R.id.wholeReview);
        refresh.setOnClickListener(button -> request());
    }

    /** Fresh numbers. A new day makes the review of yesterday old. */
    void update(long epochDay) {
        if (today != epochDay) {
            started = false;
        }
        today = epochDay;
        stats = WeeklyStats.build(AppData.get().getWorkouts(), AppData.get().getProfile(), today);
        // An empty week has no "0 sets · 0 kg" result: the card says what is missing instead.
        boolean empty = stats.getWorkouts() == 0;
        Context c = coach.requireContext();
        weekSummary.setText(!empty ? c.getString(R.string.coach_last_days, c.getString(R.string.coach_week,
                Formats.count(c, R.plurals.workouts, stats.getWorkouts()),
                Formats.count(c, R.plurals.planned_sets, stats.getSets()), ProgressText.tonnageValue(c, stats.getVolume())))
                : coach.getString(AppData.get().finishedWorkouts().isEmpty()
                ? R.string.coach_review_empty_title : R.string.coach_review_empty_period));
        // Without a single workout there are no numbers to open.
        wholeReview.setVisibility(AppData.get().finishedWorkouts().isEmpty() ? View.GONE : View.VISIBLE);
    }

    SentData answered() {
        return answered;
    }

    void forgetAnswered() {
        answered = null;
    }

    /** What the next review would send to this recipient. */
    SentData preview(String recipient) {
        SentData preview = new SentData();
        preview.packet = packet(session.data(), recipient, false);
        return preview;
    }

    private CoachPacket.Result packet(CoachContext.Data data, String recipient, boolean reduced) {
        return session.packet(data, QuestionTopics.weeklyReview(), CoachPacket.Mode.REVIEW, null, recipient, reduced);
    }

    void close() {
        if (handle != null) {
            handle.stop();
            handle = null;
            running = false;
        }
    }

    /** The numbers of the phone are always there; the AI is asked only after the user allowed it. */
    void showForToday() {
        if (isEmpty()) {
            // Nothing to send, so nothing is asked.
            start();
        } else if (coach.notSetUp()) {
            showOwn(localReview());
            showAction(R.string.coach_set_up_ai, coach::openSettings);
            refresh.setVisibility(View.GONE);
            started = false;
        } else if (coach.sharing().isDecided()) {
            startOnce();
        } else {
            showConsentNeeded();
        }
    }

    /** The question about sharing comes with the first tap that needs it. */
    void showConsentNeeded() {
        if (isEmpty()) {
            start();
            return;
        }
        showOwn(localReview() + "\n\n" + coach.getString(R.string.coach_consent_needed));
        showAction(R.string.coach_consent_review, () -> coach.sharing().ask());
        refresh.setVisibility(View.GONE);
    }

    /** Text of the app itself: no suggestions and no AI disclaimer next to it. */
    private void showOwn(String text) {
        reportText.setText(text);
        suggestions.clear();
        disclaimer.setVisibility(View.GONE);
    }

    /** True when no workout was finished in the last 7 days. */
    boolean isEmpty() {
        return stats == null || stats.getWorkouts() == 0;
    }

    /** The one main button of the card. */
    private void showAction(int text, Runnable action) {
        consent.setText(text);
        consent.setOnClickListener(button -> action.run());
        consent.setVisibility(View.VISIBLE);
    }

    void restart() {
        consent.setVisibility(View.GONE);
        start();
    }

    /** Once per screen and day; coming back to the tab never asks the AI again. */
    private void startOnce() {
        if (!started) {
            start();
        }
    }

    private void start() {
        // An empty review is not the review of the day: the next workout starts a real one.
        started = !isEmpty();
        consent.setVisibility(View.GONE);
        refresh.setVisibility(View.VISIBLE);
        if (running) {
            return;
        }
        String recipient = session.state().activeRecipient();
        String cached = session.store().getWeeklyReport(today, shareKey(recipient));
        if (isEmpty()) {
            // Nothing to review yet, so the AI is not asked. The chat still works.
            showEmpty();
            refresh.setVisibility(View.GONE);
        } else if (!session.state().allowed(recipient).contains(SharePolicy.Category.TRAINING)) {
            // Without the completed workouts there is nothing to review externally; the local cards stay.
            showOwn(localReview() + "\n\n"
                    + coach.getString(R.string.bx_review_needs_training, coach.sharing().recipientLabel()));
            refresh.setVisibility(View.GONE);
        } else if (cached != null) {
            show(CoachReport.parse(cached));
        } else if (session.state().mode == AiState.Mode.BUILT_IN) {
            request();
        } else {
            // With the user's own provider every request may cost money, so the review waits for a tap.
            showOwn(localReview() + "\n\n" + coach.getString(R.string.coach_review_tap));
        }
    }

    /** A stored review belongs to one recipient and one sharing choice. */
    private String shareKey(String recipient) {
        return recipient + "|" + session.state().allowed(recipient);
    }

    /** What will unlock the review: a first workout, or a workout inside the last 7 days. */
    private void showEmpty() {
        String text = coach.getString(AppData.get().finishedWorkouts().isEmpty()
                ? R.string.coach_review_empty_text : R.string.coach_review_empty_period_text);
        if (AppData.get().activeWorkout() != null) {
            text += " " + coach.getString(R.string.coach_review_active_note);
        }
        showOwn(text);
        showAction(R.string.go_to_today, () -> ((HeaderHost) coach.requireActivity()).selectTab(R.id.nav_today));
    }

    /** A review written by the app from its own numbers, used when the AI does not answer. */
    private String localReview() {
        StringBuilder text = new StringBuilder();
        if (stats.getBelow().isEmpty()) {
            text.append(coach.getString(R.string.review_balanced));
        } else {
            text.append(coach.getString(R.string.review_below, Labels.names(coach.requireContext(), stats.getBelow())));
        }
        String stuck = stats.getStuckExercises().stream()
                .map(exercise -> ExerciseWords.name(coach.requireContext(), exercise)).collect(Collectors.joining(", "));
        if (!stuck.isEmpty()) {
            text.append(' ').append(coach.getString(R.string.review_stuck, stuck));
        }
        return text.toString();
    }

    /** The observations calculated on this phone, with all locally enabled data. */
    void showLocalInsights() {
        if (!(coach.getActivity() instanceof BaseActivity)) {
            return;
        }
        localInsights.removeAllViews();
        if (AppData.get().finishedWorkouts().isEmpty()) {
            return;
        }
        BaseActivity activity = (BaseActivity) coach.requireActivity();
        InsightEngine.Input input = Insights.input(activity, InsightEngine.Screen.COACH);
        List<Insight> found = InsightEngine.ranked(input, InsightPrefsStore.load(activity));
        if (found.isEmpty()) {
            return;
        }
        Rows.section(localInsights, coach.getString(R.string.bx_local_title));
        for (int i = 0; i < found.size() && i < LOCAL_CARDS; i++) {
            View card = InsightViews.card(activity, found.get(i), this::showLocalInsights);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.topMargin = PageUi.dp(activity, 6);
            localInsights.addView(card, params);
        }
    }

    private void request() {
        if (running) {
            return;
        }
        running = true;
        // The numbers of the phone are there at once; the words of the AI replace them when they come.
        showOwn(localReview());
        progress.setVisibility(View.VISIBLE);
        refresh.setEnabled(false);
        CoachContext.Data data = session.data();
        SentData sent = new SentData();
        CoachRouter.Requests requests = (to, reduced) -> {
            CoachPacket.Result packet = packet(data, to, reduced);
            coach.sharing().capture(sent, packet, to);
            return CoachPrompts.weeklyReport(packet.text(), AppLanguage.locale());
        };
        CoachRouter.Handle started = session.router().send(requests,
                new Answer(sent, today, shareKey(session.state().activeRecipient())));
        // The run may already be over (finished at once); then there is nothing to stop later.
        handle = running ? started : null;
    }

    /** Waits for the review. A review is shown whole, so the pieces and the retries are not. */
    private final class Answer implements CoachRouter.Listener {
        private final SentData sent;
        private final long day;
        private final String shareKey;
        private String writer;

        Answer(SentData sent, long day, String shareKey) {
            this.sent = sent;
            this.day = day;
            this.shareKey = shareKey;
        }

        @Override
        public void onAttempt(String providerLabel, String model, boolean fallback) {
            writer = coach.getString(fallback ? R.string.coach_meta_fallback : R.string.coach_meta,
                    providerLabel, model);
        }

        @Override
        public void onDelta(String text) {
        }

        @Override
        public void onAttemptFailed(AiError error, String partial) {
        }

        @Override
        public void onNotice(CoachRouter.Reason reason, boolean switched, AiError cause) {
            coach.message(CoachTexts.notice(coach.requireContext(), reason, switched, cause));
        }

        @Override
        public void onRetrying(long delayMillis) {
        }

        @Override
        public void onContextReduced() {
        }

        @Override
        public void onDone(AiResult result) {
            answered = sent;
            session.store().setWeeklyReport(result.text, day, shareKey);
            if (finished()) {
                show(CoachReport.parse(result.text));
                reportText.append("\n\n" + writer);
                coach.updateStatus();
            }
        }

        @Override
        public void onFailed(AiError error) {
            if (finished()) {
                showOwn(localReview() + "\n\n" + coach.getString(R.string.coach_unavailable));
                coach.updateStatus();
            }
        }
    }

    /** @return false when the screen is gone and there is nothing to draw on */
    private boolean finished() {
        running = false;
        handle = null;
        if (coach.getView() == null) {
            return false;
        }
        progress.setVisibility(View.GONE);
        refresh.setEnabled(true);
        return true;
    }

    private void show(CoachReport report) {
        reportText.setText(report.getSummary());
        suggestions.show(report.getSuggestions());
        disclaimer.setVisibility(View.VISIBLE);
    }
}
