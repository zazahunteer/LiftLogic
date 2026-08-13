package com.liftlogic.app.ui;

import android.annotation.SuppressLint;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;

import com.liftlogic.app.R;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.PlannedExercise;

import java.util.ArrayList;
import java.util.List;

/** The heading of a plan day, its exercises and the rest of the whole day. One exercise is open. */
final class PlanDayList extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    private static final int HEAD = 0;
    private static final int LINE = 1;
    private static final int OPEN = 2;
    private static final int FOOT = 3;
    private static final Object SAME_ROW = new Object();

    private final ItemTouchHelper drag = new ItemTouchHelper(new Drag());
    /** The open exercise as its place in the day, or -1. */
    private int open;
    private boolean more;
    private boolean dayMore;

    void dragOn(RecyclerView list) {
        drag.attachToRecyclerView(list);
    }

    int open() {
        return open;
    }

    void show(int line) {
        open = line;
        more = false;
        notifyDataSetChanged();
    }

    void openMore() {
        more = true;
        notifyItemChanged(open + 1, SAME_ROW);
    }

    void refresh() {
        notifyDataSetChanged();
    }

    /** The heading and the line under the name follow the numbers. The steppers draw themselves. */
    void numbersChanged() {
        notifyItemChanged(0, SAME_ROW);
    }

    private RecyclerView.ViewHolder openCard;

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
        View view = type == LINE || type == OPEN ? LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_plan_line, parent, false) : PageUi.column(parent.getContext());
        if (type == HEAD || type == FOOT) {
            view.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
        }
        return new RecyclerView.ViewHolder(view) { };
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        {
            bindLine(holder, position - 1);
        }
    }

    @Override
    public void onViewRecycled(@NonNull RecyclerView.ViewHolder holder) {
        if (holder == openCard) {
            openCard = null;
        }
    }

    private void bindHead(LinearLayout head) {
        head.removeAllViews();
    }

    /** The rest of the whole day: behind "More" until it is set, then always visible with its way back. */
    private void bindFoot(LinearLayout foot) {
        foot.removeAllViews();
    }

    /** Exercises with a rest of their own do not follow the day, and the screen says so. */
    private void addOwnRests(LinearLayout foot, DayPlan day) {
        List<PlannedExercise> own = new ArrayList<>(day.getExercises());
        own.removeIf(line -> line.getRestOverrideSeconds() == null && line.getRestSeconds() <= 0);
        if (own.isEmpty()) {
            return;
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private void bindLine(RecyclerView.ViewHolder holder, int index) {
        View view = holder.itemView;
        boolean isOpen = index == open;
        View head = view.findViewById(R.id.lineHead);
        head.setOnClickListener(tapped -> show(isOpen ? -1 : index));
        // The handle takes the row at once. A long press on the row does the same.
        head.findViewById(R.id.choiceEnd).setOnTouchListener((handle, touch) -> {
            if (touch.getActionMasked() == MotionEvent.ACTION_DOWN) {
                drag.startDrag(holder);
            }
            return true;
        });
        LinearLayout editor = view.findViewById(R.id.lineEditor);
        editor.removeAllViews();
        editor.setVisibility(isOpen ? View.VISIBLE : View.GONE);
        if (isOpen) {
            openCard = holder;
        }
    }

    private void fillEditor(LinearLayout editor, PlannedExercise line, int index) {
        PageUi.more(editor, this::openMore);
    }

    private boolean moveBy(PlannedExercise line, int step) {
        refresh();
        return true;
    }

    private void move(int from, int to) {
        if (open == from) {
            open = to;
        } else if (from < open && to >= open) {
            open--;
        } else if (from > open && to <= open) {
            open++;
        }
    }

    private final class Drag extends ItemTouchHelper.SimpleCallback {
        private boolean hasMoved;

        Drag() {
            super(ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0);
        }

        @Override
        public int getMovementFlags(@NonNull RecyclerView list, @NonNull RecyclerView.ViewHolder holder) {
            int type = holder.getItemViewType();
            return type == LINE || type == OPEN ? super.getMovementFlags(list, holder) : 0;
        }

        @Override
        public boolean onMove(@NonNull RecyclerView list, @NonNull RecyclerView.ViewHolder moved,
                @NonNull RecyclerView.ViewHolder target) {
            int from = moved.getBindingAdapterPosition() - 1;
            int to = target.getBindingAdapterPosition() - 1;
            move(from, to);
            hasMoved = true;
            notifyItemMoved(from + 1, to + 1);
            return true;
        }

        @Override
        public void onSwiped(@NonNull RecyclerView.ViewHolder holder, int direction) {
        }

        /**
         * The finger is up: the new order is stored, and the rows get their new places. This can come in
         * the middle of a layout, so it waits for its end. A row that was only held changes nothing.
         */
        @Override
        public void clearView(@NonNull RecyclerView list, @NonNull RecyclerView.ViewHolder holder) {
            super.clearView(list, holder);
            if (hasMoved) {
                hasMoved = false;
                list.post(() -> {
                    refresh();
                });
            }
        }
    }
}
