package com.liftlogic.app.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.SlotReplacement;
import com.liftlogic.app.core.engine.Supersets;
import com.liftlogic.app.core.model.Workout;

/** The exercises of the workout. One is open with its sets, the others are one line each. */
final class WorkoutList extends RecyclerView.Adapter<WorkoutList.Holder> {
    private static final int LINE = 0;
    private static final int OPEN = 1;
    private static final int END = 2;
    /** The list fills the same card again, so TalkBack stays on the button that was pressed. */
    private static final Object SAME_CARD = new Object();

    static final class Holder extends RecyclerView.ViewHolder {
        /** The sets, when this is the open exercise. */
        private SetTable table;

        Holder(View view) {
            super(view);
        }
    }

    private final WorkoutActivity screen;
    private final ExerciseCards cards;
    private String openId;
    private SetTable table;

    WorkoutList(WorkoutActivity screen, ExerciseCards cards, String openId) {
        this.screen = screen;
        this.cards = cards;
        this.openId = openId;
    }

    /** The exercise that is open, or null. */
    @Nullable
    String openId() {
        return openId;
    }

    /** Closes the open exercise and opens this one. Null closes all. */
    void open(@Nullable String exerciseId) {
        commit(true);
        openId = exerciseId;
        refresh();
    }

    /** Draws every line again from the workout of now. */
    void refresh() {
        if (openId != null && screen.rowOf(openId) == null) {
            openId = Supersets.current(screen.workout());
        }
        if (openId == null) {
            table = null;
        }
        notifyItemRangeChanged(0, getItemCount(), SAME_CARD);
    }

    /** The sets of the open exercise, or null while it is not on the screen. */
    @Nullable
    SetTable table() {
        return table;
    }

    /** Saves a number that is still open. @param ask false when the screen goes away */
    void commit(boolean ask) {
        if (table != null) {
            table.commit(ask);
        }
    }

    @Override
    public int getItemCount() {
        return screen.rows().size() + 1;
    }

    @Override
    public int getItemViewType(int position) {
        if (position == screen.rows().size()) {
            return END;
        }
        return screen.rows().get(position).exercise.getId().equals(openId) ? OPEN : LINE;
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
        int layout = type == OPEN ? R.layout.item_workout_open
                : type == END ? R.layout.item_workout_end : R.layout.item_exercise_choice;
        View view = LayoutInflater.from(parent.getContext()).inflate(layout, parent, false);
        if (type == LINE) {
            ((ViewGroup.MarginLayoutParams) view.getLayoutParams()).bottomMargin =
                    PageUi.dp(parent.getContext(), 8);
            view.setBackgroundResource(R.drawable.bg_group);
            view.setClipToOutline(true);
            view.setForeground(AppCompatResources.getDrawable(parent.getContext(),
                    PageUi.ripple(parent.getContext())));
        }
        return new Holder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        int type = getItemViewType(position);
        if (type == END) {
            bindEnd(holder.itemView);
            return;
        }
        WorkoutRow row = screen.rows().get(position);
        if (type == OPEN) {
            table = OpenExercise.bind(screen, cards, holder.itemView, row);
            holder.table = table;
        } else {
            bindLine(holder.itemView, row);
        }
    }

    /** Scrolled away with a number open: the number is saved when the list stands still. */
    @Override
    public void onViewDetachedFromWindow(@NonNull Holder holder) {
        SetTable left = holder.table;
        if (left != null && left.isEditing()) {
            holder.itemView.post(() -> left.commit(true));
        }
    }

    @Override
    public void onViewRecycled(@NonNull Holder holder) {
        if (holder.table == table) {
            table = null;
        }
        holder.table = null;
    }

    private void bindLine(View view, WorkoutRow row) {
        Workout workout = screen.workout();
        String id = row.exercise.getId();
        int logged = workout.plannedSetsDone(id);
        int planned = row.target.getSets();
        boolean done = logged >= planned;
        String sets = done ? Formats.count(screen, R.plurals.sets_all_done, logged)
                : screen.getString(R.string.sets_progress, logged, planned);
        String line = SupersetText.join(sets, SupersetText.place(screen, Supersets.linesOf(workout), id));
        // A finished exercise needs no warning.
        boolean closed = SlotReplacement.isClosed(workout, id);
        String remark = row.painMark != null && !done && !closed ? row.painMark : row.note;
        ExerciseRows.bind(view, row.exercise, line, remark, done ? R.drawable.ic_check : R.drawable.ic_expand_more);
        ((TextView) view.findViewById(R.id.choiceRating)).setTextColor(
                screen.getColor(remark != null && remark.equals(row.painMark) ? R.color.warning : R.color.text_muted));
        view.setAlpha(done ? .7f : 1);
        view.setOnClickListener(tapped -> screen.open(row));
        Spoken.clickLabel(view, R.string.workout_open_spoken);
    }

    private void bindEnd(View view) {
        MaterialButton add = view.findViewById(R.id.addExercise);
        add.setOnClickListener(tapped -> cards.pick());
        // An empty workout needs an exercise first, so that button calls then.
        boolean empty = screen.workout().getExerciseOrder().isEmpty();
        if (empty) {
            ButtonStyles.setPrimary(add, true);
        } else {
            ButtonStyles.setGhost(add);
        }
        MaterialButton finish = view.findViewById(R.id.finishWorkout);
        finish.setEnabled(!screen.finishFlow().isCompleting());
        finish.setOnClickListener(tapped -> screen.finishFlow().confirmFinish());
        // The light button is the tick of the next set until nothing is left.
        ButtonStyles.setPrimary(finish, !empty && Supersets.current(screen.workout()) == null);
    }
}
