package com.liftlogic.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.widget.NestedScrollView;
import androidx.fragment.app.Fragment;

import com.liftlogic.app.R;
import com.liftlogic.app.data.ai.AiSession;
import com.liftlogic.app.data.ai.CoachRouter;

import java.time.LocalDate;

/**
 * The Coach tab, one page: the card of the week ({@link CoachReview}), then the conversation
 * ({@link CoachChat}) with a few ready questions, and the line for a question at the bottom.
 *
 * Who answers is decided by {@link CoachRouter}: LiftLogic's built-in AI or the user's own provider, with an
 * optional fallback. Every answer shows its provider and model, and a fallback answer is a separate, marked
 * message. What may be sent is decided in {@link CoachSharing} and always one tap away in "What is sent?".
 *
 * The tab is created once and then shown or hidden, so the draft, the scroll position and a running answer
 * survive switching tabs, and coming back to the tab never sends a request again.
 *
 * The numbers are calculated by the app itself; the model only explains them.
 */
public class CoachFragment extends Fragment {
    /** Within this distance from the end, new text keeps the list at the end. */
    private static final int FOLLOW_DP = 160;

    private AiSession session;
    private CoachSharing sharing;
    private CoachReview review;
    private CoachChat chat;
    /** Why the AI can not answer now, or null when it can. */
    private CoachRouter.Reason blocked;
    private boolean offline;
    private NestedScrollView scroll;

    CoachSharing sharing() {
        return sharing;
    }

    CoachReview review() {
        return review;
    }

    CoachChat chat() {
        return chat;
    }

    boolean canAnswer() {
        return blocked == null && !offline;
    }

    /** No AI is chosen yet. The card of the week holds the one button for that. */
    boolean notSetUp() {
        return blocked == CoachRouter.Reason.NOT_CONNECTED;
    }

    /** Who answers now, or why nobody does. */
    String whoAnswers() {
        return offline ? getString(R.string.coach_status_offline)
                : blocked != null ? getString(CoachTexts.status(blocked))
                : getString(R.string.coach_status_ready, session.router().activeLabel());
    }

    void openSettings() {
        startActivity(new Intent(requireContext(), MyAiActivity.class));
    }

    void message(String text) {
        if (getActivity() instanceof BaseActivity) {
            ((BaseActivity) getActivity()).showMessage(text);
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_coach, container, false);
        scroll = view.findViewById(R.id.scroll);
        session = AiSession.get(requireContext());
        if (session == null) {
            showSignedOut(view);
            return view;
        }
        sharing = new CoachSharing(this, session);
        review = new CoachReview(this, session, view);
        chat = new CoachChat(this, session, view);
        view.findViewById(R.id.coachProblemAction).setOnClickListener(button -> openSettings());
        view.findViewById(R.id.whatIsSent).setOnClickListener(button -> sharing.showDetails(button));
        view.findViewById(R.id.wholeReview).setOnClickListener(button ->
                startActivity(Places.of(requireContext(), "review")));
        review.update(LocalDate.now().toEpochDay());
        chat.load();
        return view;
    }

    /** Signed out in the meantime: nothing can be sent, and the screen says so. */
    private void showSignedOut(View view) {
        for (int id : new int[]{R.id.coachBar, R.id.refreshReport, R.id.wholeReview, R.id.coachDisclaimer}) {
            view.findViewById(id).setVisibility(View.GONE);
        }
        ((TextView) view.findViewById(R.id.reportText)).setText(R.string.coach_signed_out);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (!isHidden()) {
            onShown();
        }
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden && isResumed()) {
            onShown();
        } else if (hidden && chat != null) {
            chat.input().hideKeyboard();
        }
    }

    /** The tab became visible: fresh numbers, the right header, and the review once per screen. */
    private void onShown() {
        if (getView() == null) {
            return;
        }
        if (getActivity() instanceof HeaderHost) {
            ((HeaderHost) requireActivity()).setHeader(getString(R.string.tab_coach), null);
        }
        if (session == null) {
            return;
        }
        // The settings may have changed in Coach settings.
        updateStatus();
        review.update(LocalDate.now().toEpochDay());
        review.showLocalInsights();
        review.showForToday();
        chat.updateStarters();
    }

    @Override
    public void onDestroyView() {
        if (chat != null) {
            chat.close();
            review.close();
        }
        super.onDestroyView();
    }

    /** One real cause and one way to repair it, above the line for a question. Nothing when all works. */
    void updateStatus() {
        View view = getView();
        if (view == null) {
            return;
        }
        BaseActivity activity = getActivity() instanceof BaseActivity ? (BaseActivity) getActivity() : null;
        offline = activity != null && !activity.isOnline();
        blocked = session.router().unavailableReason();
        view.findViewById(R.id.coachProblem).setVisibility(canAnswer() || notSetUp() ? View.GONE : View.VISIBLE);
        ((TextView) view.findViewById(R.id.coachProblemText)).setText(whoAnswers());
        view.findViewById(R.id.coachProblemAction).setVisibility(offline ? View.GONE : View.VISIBLE);
        // Without an AI a question has nobody to go to: Set up in the card is the next step.
        view.findViewById(R.id.inputBar).setVisibility(notSetUp() ? View.GONE : View.VISIBLE);
        chat.refresh();
        chat.updateStarters();
    }

    /**
     * Keeps the newest message in view. While the user reads older messages,
     * new text does not pull the list down; their own send always does.
     */
    void scrollDown(boolean always) {
        View content = scroll.getChildAt(0);
        int distance = content == null ? 0 : content.getBottom() - (scroll.getScrollY() + scroll.getHeight());
        if (always || distance < PageUi.dp(requireContext(), FOLLOW_DP)) {
            // scrollTo, not fullScroll: fullScroll moves the focus and would close the keyboard.
            scroll.post(() -> {
                View last = scroll.getChildAt(0);
                if (last != null) {
                    scroll.scrollTo(0, Math.max(0, last.getHeight() - scroll.getHeight()));
                }
            });
        }
    }
}
