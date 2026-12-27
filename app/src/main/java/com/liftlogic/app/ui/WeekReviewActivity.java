package com.liftlogic.app.ui;

import android.widget.LinearLayout;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.PeriodReview;
import com.liftlogic.app.core.engine.ProgressAnalytics;
import com.liftlogic.app.core.engine.TrainingBlock;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.ui.views.MuscleBarsView;
import com.liftlogic.app.ui.views.SegmentedView;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The review of the last week or block: one suggestion, the sets of every muscle, what grows and what does not. */
public class WeekReviewActivity extends ProfilePage {
    private static final int WEEK_DAYS = 7;
    private static final int BLOCK_DAYS = 28;

    private final Runnable historyChanged = this::redraw;
    private boolean block;

    @Override
    protected void onStart() {
        super.onStart();
        // The older workouts may arrive while the page is open.
        AppData.get().observe(historyChanged);
    }

    @Override
    protected void onStop() {
        AppData.get().unobserve(historyChanged);
        super.onStop();
    }

    @Override
    int title() {
        return R.string.rev_title;
    }

    @Override
    void draw(LinearLayout content) {
        UserProfile p = AppData.get().getProfile();
        long today = LocalDate.now().toEpochDay();
        TrainingBlock current = TrainingBlock.of(p, today);
        SegmentedView period = new SegmentedView(this);
        period.setOptions(Arrays.asList(getString(R.string.rev_week),
                getString(current == null ? R.string.rev_block : R.string.rev_this_block)));
        period.select(block ? 1 : 0);
        period.setListener(index -> {
            block = index == 1;
            redraw();
        });
        content.addView(period);
        long from = block && current != null ? current.from : today - (block ? BLOCK_DAYS : WEEK_DAYS) + 1;
        PeriodReview review = PeriodReview.of(AppData.get().finishedWorkouts(), p, from, today);
        if (review.workouts.isEmpty()) {
            content.addView(PageUi.text(this, getString(R.string.rev_empty), R.style.Text_Secondary));
            content.addView(PageUi.action(this, getString(R.string.go_to_today), true,
                    () -> startActivity(Places.tab(this, R.id.nav_today))));
            return;
        }
        ProgressAnalytics.Tonnage totals = ProgressAnalytics.tonnage(review.workouts);
        content.addView(PageUi.text(this, getString(R.string.coach_week,
                Formats.count(this, R.plurals.workouts, review.workouts.size()),
                Formats.count(this, R.plurals.planned_sets, totals.sets), ProgressText.tonnage(this, totals))
                + "\n" + ProgressText.range(review.from, review.to), R.style.Text_Secondary));
        showSuggestion(content, review, p);
        showVolume(content, review);
        showExercises(content, R.string.rev_growing, review.growing);
        showExercises(content, R.string.rev_standing, review.standing);
        if (review.growing.isEmpty() && review.standing.isEmpty()) {
            content.addView(PageUi.text(this, getString(R.string.rev_too_early), R.style.Text_Caption));
        }
        if (AppData.get().historyMayBeIncomplete()) {
            content.addView(PageUi.text(this, getString(R.string.rd_records_limited), R.style.Text_Caption));
        }
    }

    private void showSuggestion(LinearLayout content, PeriodReview review, UserProfile profile) {
        PeriodReview.Suggestion suggestion = review.suggestion;
        Rows.section(content, getString(R.string.rev_next_week));
        content.addView(PageUi.text(this, words(review, profile), R.style.Text_Body));
        if (suggestion.change == 0) {
            return;
        }
        if (profile.planLocked()) {
            content.addView(PageUi.text(this, getString(R.string.coach_locked_note), R.style.Text_Caption));
            return;
        }
        content.addView(PageUi.action(this, getString(R.string.pch_show), true, () -> PlanChangeSheet.show(this,
                AppData.get().plans().propose(suggestion.volume.muscle, suggestion.change), null,
                new PlanChangeSheet.Decision() {
                    @Override
                    public void accepted(boolean yes) {
                        if (yes) {
                            redraw();
                        }
                    }

                    @Override
                    public void undone() {
                        redraw();
                    }
                })));
    }

    private String words(PeriodReview review, UserProfile profile) {
        PeriodReview.Suggestion suggestion = review.suggestion;
        switch (suggestion.kind) {
            case EASY_WEEK:
                return getString(R.string.rev_easy_week);
            case TRY_THE_NEW_PLAN:
                return getString(R.string.rev_new_plan, ProgressText.day(profile.getPlanStartEpochDay()));
            case TRAIN_AS_PLANNED:
                return getString(R.string.rev_missed, review.workouts.size(), review.planned);
            case ADD_SETS:
            case REMOVE_SETS:
                PeriodReview.Volume volume = suggestion.volume;
                int count = Math.abs(suggestion.change);
                return getResources().getQuantityString(
                        suggestion.change > 0 ? R.plurals.rev_add_sets : R.plurals.rev_remove_sets, count,
                        Labels.of(this, volume.muscle), count, ProgressText.oneDecimal(volume.sets),
                        volume.target.min, volume.target.max);
            case DO_PLANNED_SETS:
                return getString(R.string.rev_do_planned, Labels.of(this, suggestion.volume.muscle),
                        ProgressText.oneDecimal(suggestion.volume.sets),
                        ProgressText.oneDecimal(suggestion.volume.planned));
            case ADD_EXERCISE:
                return getString(R.string.rev_add_exercise, Labels.of(this, suggestion.volume.muscle),
                        ProgressText.oneDecimal(suggestion.volume.sets), suggestion.volume.target.min,
                        suggestion.volume.target.max);
            case STANDS_STILL:
                return getString(R.string.rev_stands_still, ExerciseWords.name(this, suggestion.exercise));
            default:
                return getString(R.string.rev_keep_going);
        }
    }

    private void showVolume(LinearLayout content, PeriodReview review) {
        Rows.section(content, getString(R.string.rev_volume));
        List<MuscleBarsView.Bar> bars = new ArrayList<>();
        StringBuilder spoken = new StringBuilder();
        for (PeriodReview.Volume item : review.volumes) {
            String name = Labels.of(this, item.muscle);
            bars.add(new MuscleBarsView.Bar(name, (float) item.sets, item.target.min, item.target.max));
            spoken.append(name).append(' ').append(ProgressText.oneDecimal(item.sets)).append(", ")
                    .append(getString(R.string.rd_target_range, item.target.min, item.target.max)).append(". ");
        }
        MuscleBarsView view = new MuscleBarsView(this);
        view.setBars(bars);
        view.setContentDescription(spoken.toString());
        content.addView(view);
        content.addView(PageUi.text(this, getString(R.string.rev_volume_hint), R.style.Text_Caption));
    }

    private void showExercises(LinearLayout content, int title, List<Exercise> exercises) {
        if (exercises.isEmpty()) {
            return;
        }
        Rows.section(content, getString(title));
        LinearLayout group = Rows.group(content);
        for (Exercise exercise : exercises) {
            Rows.add(group, 0, ExerciseWords.name(this, exercise), null, null, () -> startActivity(ExerciseDetailActivity.intent(
                    this, exercise.getId(), ExerciseDetailActivity.ENTRY_PROGRESS)));
        }
    }
}
