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
import com.liftlogic.app.core.engine.ProgressAnalytics;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.ProgressFilters;
import com.liftlogic.app.data.body.BodyRepository;
import com.liftlogic.app.ui.views.SegmentedView;

import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;

/** The third tab: everything about results, in three places. Strength, History and Body. */
public class ProgressFragment extends Fragment {
    private View root;
    private ProgressFilters filters;
    private SegmentedView placeSelector;
    private StrengthPanel strengthPanel;
    private BodyPanel bodyPanel;
    private HistoryPanel historyPanel;
    private BodyRepository observedBody;
    private final Runnable bodyChanged = () -> {
        if (root != null && isAdded() && !isHidden() && filters.place() == ProgressFilters.PLACE_BODY) {
            render();
        }
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup parent, @Nullable Bundle state) {
        root = LowScreen.unpin(inflater.inflate(R.layout.fragment_progress, parent, false), R.id.selectors, R.id.progressScroll);
        filters = new ProgressFilters(requireContext());
        BaseActivity activity = (BaseActivity) requireActivity();
        placeSelector = root.findViewById(R.id.placeSelector);
        placeSelector.setOptions(Arrays.asList(getString(R.string.rd_strength), getString(R.string.history_title),
                getString(R.string.bx_body)));
        placeSelector.setListener(index -> {
            filters.place(index);
            render();
            ((NestedScrollView) root.findViewById(R.id.progressScroll)).scrollTo(0, 0);
        });
        strengthPanel = new StrengthPanel(activity, root, filters);
        bodyPanel = new BodyPanel(activity, root.findViewById(R.id.bodySection), filters);
        historyPanel = new HistoryPanel(activity, root.findViewById(R.id.historySection));
        return root;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (!isHidden()) {
            render();
        }
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden && root != null && isResumed()) {
            render();
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        if (observedBody != null) {
            observedBody.unobserve(bodyChanged);
            observedBody = null;
        }
    }

    private void render() {
        if (root == null || !isAdded()) {
            return;
        }
        ((HeaderHost) requireActivity()).setHeader(getString(R.string.tab_progress), null);
        int place = filters.place();
        placeSelector.select(place);
        show(R.id.bodySection, place == ProgressFilters.PLACE_BODY);
        show(R.id.historySection, place == ProgressFilters.PLACE_HISTORY);
        show(R.id.strengthSection, false);
        show(R.id.emptyCard, false);
        show(R.id.syncNote, false);
        if (place == ProgressFilters.PLACE_BODY) {
            renderBody();
        } else if (place == ProgressFilters.PLACE_HISTORY) {
            renderHistory();
        } else {
            renderSyncNote();
            if (!showNothingLogged(AppData.get().finishedWorkouts())) {
                show(R.id.strengthSection, true);
                strengthPanel.render();
            }
        }
    }

    private void show(int id, boolean visible) {
        root.findViewById(id).setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private void renderBody() {
        BodyRepository repository = BodyRepository.get(requireContext());
        if (repository != null && repository != observedBody) {
            if (observedBody != null) {
                observedBody.unobserve(bodyChanged);
            }
            observedBody = repository;
            repository.observe(bodyChanged);
        }
        bodyPanel.render();
        bodyPanel.onShown();
    }

    private void renderHistory() {
        Long day = filters.takeHistoryDay();
        if (day != null) {
            historyPanel.show(day);
            ((NestedScrollView) root.findViewById(R.id.progressScroll)).scrollTo(0, 0);
        }
        historyPanel.render();
    }

    private void renderSyncNote() {
        AppData.SyncState state = AppData.get().syncState();
        show(R.id.syncNote, state != AppData.SyncState.SYNCED);
        ((TextView) root.findViewById(R.id.syncNote)).setText(state == AppData.SyncState.REFRESHING
                ? R.string.rd_sync_updating : R.string.rd_sync_saved);
    }

    /** @return true when there is no working set at all, and the card says why */
    private boolean showNothingLogged(List<Workout> all) {
        if (all.isEmpty()) {
            boolean checking = AppData.get().syncState() == AppData.SyncState.REFRESHING;
            showEmpty(checking ? R.string.rd_checking_workouts : R.string.rd_no_workouts,
                    checking ? 0 : R.string.progress_empty_strength);
            return true;
        }
        if (ProgressAnalytics.loggedExercises(all, ZoneId.systemDefault()).isEmpty()) {
            showEmpty(R.string.progress_no_work, R.string.progress_no_work_text);
            return true;
        }
        return false;
    }

    /** @param text one line about what will appear here, or 0 while the history is still loading */
    private void showEmpty(int title, int text) {
        show(R.id.emptyCard, true);
        ((TextView) root.findViewById(R.id.emptyTitle)).setText(title);
        show(R.id.emptyText, text != 0);
        if (text != 0) {
            ((TextView) root.findViewById(R.id.emptyText)).setText(text);
        }
        // With a workout in progress the Resume bar is already the next step; "Go to Today" would repeat it.
        show(R.id.emptyAction, AppData.get().activeWorkout() == null);
        root.findViewById(R.id.emptyAction).setOnClickListener(
                view -> ((HeaderHost) requireActivity()).selectTab(R.id.nav_today));
        // A record from before the app needs no workout.
        root.findViewById(R.id.emptyRecords).setOnClickListener(
                view -> startActivity(new Intent(requireContext(), RecordsActivity.class)));
    }
}
