package com.liftlogic.app.ui;

import android.annotation.SuppressLint;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;
import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.RestPolicy;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.Prefs;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntSupplier;

/** The heading of a plan day, its exercises and the rest of the whole day. One exercise is open. */
final class PlanDayList extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    private static final int HEAD = 0;
    private static final int LINE = 1;
    private static final int OPEN = 2;
    private static final int FOOT = 3;
    private static final Object SAME_ROW = new Object();

    private final PlanDayActivity screen;
    private final ItemTouchHelper drag = new ItemTouchHelper(new Drag());
    /** The open exercise as its place in the day, or -1. */
    private int open;
    private boolean more;
    private boolean dayMore;

    PlanDayList(PlanDayActivity screen, int open) {
        this.screen = screen;
        this.open = open;
    }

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
        if (open >= lines().size()) {
            open = -1;
        }
        notifyDataSetChanged();
    }

    /** The heading and the line under the name follow the numbers. The steppers draw themselves. */
    void numbersChanged() {
        notifyItemChanged(0, SAME_ROW);
        RecyclerView.ViewHolder card = openCard;
        if (card != null && open >= 0 && open < lines().size()) {
            ((TextView) card.itemView.findViewById(R.id.choiceMeta)).setText(
                    PlanWords.line(screen, screen.day(), lines().get(open)));
        }
    }

    private RecyclerView.ViewHolder openCard;

    private List<PlannedExercise> lines() {
        return screen.day().getExercises();
    }

    @Override
    public int getItemCount() {
        return screen.day() == null ? 0 : lines().size() + 2;
    }

    @Override
    public int getItemViewType(int position) {
        return position == 0 ? HEAD : position == lines().size() + 1 ? FOOT : position - 1 == open ? OPEN : LINE;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
        View view = type == LINE || type == OPEN ? LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_plan_line, parent, false) : PageUi.column(parent.getContext());
        if (type == HEAD || type == FOOT) {
            view.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
        } else {
            widenHandle(view.findViewById(R.id.choiceEnd));
        }
        return new RecyclerView.ViewHolder(view) { };
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        int type = getItemViewType(position);
        if (type == HEAD) {
            bindHead((LinearLayout) holder.itemView);
        } else if (type == FOOT) {
            bindFoot((LinearLayout) holder.itemView);
        } else {
            bindLine(holder, position - 1);
        }
    }

    @Override
    public void onViewRecycled(@NonNull RecyclerView.ViewHolder holder) {
        if (holder == openCard) {
            openCard = null;
        }
    }

    /** The sign stays small, the place for the finger is as big as any button. */
    private void widenHandle(View handle) {
        ViewGroup.LayoutParams params = handle.getLayoutParams();
        int side = screen.getResources().getDimensionPixelSize(R.dimen.touch_target);
        int around = (side - params.width) / 2;
        params.width = side;
        params.height = side;
        handle.setPadding(around, around, around, around);
    }

    private void bindHead(LinearLayout head) {
        head.removeAllViews();
        DayPlan day = screen.day();
        TextView name = PageUi.text(screen, Formats.dayName(screen, screen.dayIndex(), day.getTitle()),
                R.style.Text_ScreenTitle);
        ViewCompat.setAccessibilityHeading(name, true);
        head.addView(name);
        String muscles = PlanWords.muscles(screen, day);
        TextView size = PageUi.text(screen, muscles.isEmpty() ? PlanWords.size(screen, day)
                : muscles + "\n" + PlanWords.size(screen, day), R.style.Text_Secondary);
        size.setPadding(0, 0, 0, PageUi.dp(screen, 12));
        head.addView(size);
        if (AppData.get().getProfile().planLocked()) {
            head.addView(PageUi.text(screen, screen.getString(R.string.plan_edit_note_locked), R.style.Text_Caption));
        } else if (AppData.get().activeWorkout() != null) {
            head.addView(PageUi.text(screen, screen.getString(R.string.plan_edit_note), R.style.Text_Caption));
        }
    }

    /** The rest of the whole day: behind "More" until it is set, then always visible with its way back. */
    private void bindFoot(LinearLayout foot) {
        foot.removeAllViews();
        DayPlan day = screen.day();
        boolean set = day.getDefaultRestSeconds() != null;
        if (!set && !dayMore) {
            PageUi.more(foot, () -> {
                dayMore = true;
                refresh();
            });
            return;
        }
        IntSupplier rest = () -> RestPolicy.seconds(null, day, AppData.get().getProfile(),
                new Prefs(screen).getRestSeconds());
        StepRow[] row = new StepRow[1];
        row[0] = new StepRow(foot, screen.getString(set ? R.string.plan_this_day : R.string.plan_day_rest),
                () -> PlanWords.rest(screen, rest.getAsInt()), step -> {
                    boolean first = day.getDefaultRestSeconds() == null;
                    day.setDefaultRestSeconds(Math.max(0, Math.min(PlanLineEditor.MAX_REST,
                            rest.getAsInt() + step * PlanLineEditor.REST_STEP)));
                    screen.edited();
                    if (first) {
                        foot.post(this::refresh);
                    }
                }).say(() -> PlanWords.restSpoken(screen, rest.getAsInt()));
        row[0].onValue(R.string.set_change_spoken, () -> NumberDialog.ask(screen,
                screen.getString(R.string.ux_day_rest_seconds_0_means_no_rest), String.valueOf(rest.getAsInt()), 0,
                PlanLineEditor.MAX_REST, seconds -> {
                    day.setDefaultRestSeconds((int) seconds);
                    screen.edited();
                    refresh();
                }));
        addOwnRests(foot, day);
        if (set) {
            foot.addView(PageUi.action(screen, screen.getString(R.string.ux_use_inherited_rest), false, () -> {
                day.setDefaultRestSeconds(null);
                screen.edited();
                refresh();
            }));
        }
    }

    /** Exercises with a rest of their own do not follow the day, and the screen says so. */
    private void addOwnRests(LinearLayout foot, DayPlan day) {
        List<PlannedExercise> own = new ArrayList<>(day.getExercises());
        own.removeIf(line -> line.getRestOverrideSeconds() == null && line.getRestSeconds() <= 0);
        if (own.isEmpty()) {
            return;
        }
        foot.addView(PageUi.text(screen, Formats.count(screen, R.plurals.plan_own_rests, own.size()),
                R.style.Text_Caption));
        foot.addView(PageUi.action(screen, screen.getString(R.string.rest_for_all_use), false, () -> {
            for (PlannedExercise line : own) {
                line.setRestOverrideSeconds(null);
                line.setRestSeconds(0);
            }
            screen.edited();
            refresh();
        }));
    }

    @SuppressLint("ClickableViewAccessibility")
    private void bindLine(RecyclerView.ViewHolder holder, int index) {
        View view = holder.itemView;
        PlannedExercise line = lines().get(index);
        boolean isOpen = index == open;
        View head = view.findViewById(R.id.lineHead);
        Exercise exercise = ExerciseCatalog.byId(line.getExerciseId());
        String words = PlanWords.line(screen, screen.day(), line);
        if (exercise != null) {
            ExerciseRows.bind(head, exercise, words, null, R.drawable.ic_drag);
        } else {
            ((TextView) head.findViewById(R.id.choiceName)).setText(line.getExerciseId());
            ((TextView) head.findViewById(R.id.choiceMeta)).setText(words);
        }
        head.setOnClickListener(tapped -> show(isOpen ? -1 : index));
        Spoken.clickLabel(head, isOpen ? R.string.plan_line_close_spoken : R.string.plan_line_open_spoken);
        ViewCompat.setStateDescription(head, screen.getString(isOpen ? R.string.gx_expanded : R.string.gx_collapsed));
        addMoves(head, line);
        ((MaterialCardView) view).setStrokeWidth(isOpen ? PageUi.dp(screen, 1) : 0);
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
            fillEditor(editor, line, index);
        }
    }

    private void fillEditor(LinearLayout editor, PlannedExercise line, int index) {
        PlanLineEditor numbers = new PlanLineEditor(screen, screen.day(), line);
        numbers.addMain(editor);
        View buttons = LayoutInflater.from(screen).inflate(R.layout.view_plan_line_actions, editor, false);
        editor.addView(buttons);
        buttons.findViewById(R.id.lineReplace).setOnClickListener(tapped -> screen.replace(index));
        buttons.findViewById(R.id.lineRemove).setOnClickListener(tapped -> screen.remove(index));
        Exercise exercise = ExerciseCatalog.byId(line.getExerciseId());
        View technique = buttons.findViewById(R.id.lineHow);
        technique.setVisibility(exercise == null ? View.GONE : View.VISIBLE);
        technique.setOnClickListener(tapped -> TechniqueSheet.show(screen, exercise, () -> screen.startActivity(
                ExerciseDetailActivity.intent(screen, exercise.getId(), ExerciseDetailActivity.ENTRY_LIBRARY))));
        if (more) {
            numbers.addMore(editor, index);
        } else {
            PageUi.more(editor, this::openMore);
        }
    }

    /** TalkBack moves an exercise without dragging. */
    private void addMoves(View head, PlannedExercise line) {
        ViewCompat.addAccessibilityAction(head, screen.getString(R.string.ux_move_up),
                (view, arguments) -> moveBy(line, -1));
        ViewCompat.addAccessibilityAction(head, screen.getString(R.string.ux_move_down),
                (view, arguments) -> moveBy(line, 1));
    }

    private boolean moveBy(PlannedExercise line, int step) {
        int from = lines().indexOf(line);
        int to = from + step;
        if (from < 0 || to < 0 || to >= lines().size()) {
            return false;
        }
        move(from, to);
        screen.edited();
        refresh();
        return true;
    }

    private void move(int from, int to) {
        lines().add(to, lines().remove(from));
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
            if (from < 0 || to < 0 || to >= lines().size()) {
                return false;
            }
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
                    screen.edited();
                    refresh();
                });
            }
        }
    }
}
