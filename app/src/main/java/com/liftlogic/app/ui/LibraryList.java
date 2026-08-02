package com.liftlogic.app.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import com.liftlogic.app.R;
import com.liftlogic.app.core.model.Exercise;

import java.util.ArrayList;
import java.util.List;

/** The rows of the library: headings of the body parts and the exercises, each with its picture. */
final class LibraryList extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    private static final int HEADING = 0;
    private static final int EXERCISE = 1;
    private static final int EMPTY = 2;
    private static final int FOOTER = 3;

    /** What a row does and how it looks. The screen knows whether it browses or picks. */
    interface Callbacks {
        void onExercise(Exercise exercise);

        /** A tap on the picture, only while picking: the pictures and the steps without leaving the list. */
        void onPicture(Exercise exercise);

        void onClear();

        /** The sign at the end of the row. */
        int sign(Exercise exercise);

        /** Null when it can be chosen, or why it can not. */
        @Nullable
        String taken(Exercise exercise);

        boolean isPicking();

        boolean isChosen(Exercise exercise);
    }

    static final class Item {
        final int type;
        final String text;
        final Exercise exercise;

        private Item(int type, String text, Exercise exercise) {
            this.type = type;
            this.text = text;
            this.exercise = exercise;
        }

        static Item heading(String name) {
            return new Item(HEADING, name, null);
        }

        /** @param rating a third line about the chosen muscle, or null */
        static Item row(Exercise exercise, String rating) {
            return new Item(EXERCISE, rating, exercise);
        }

        static Item empty() {
            return new Item(EMPTY, null, null);
        }

        static Item footer() {
            return new Item(FOOTER, null, null);
        }

        /** Stable between two draws: an exercise by its id. */
        long id() {
            return exercise != null ? exercise.getId().hashCode() & 0xffffffffL
                    : text != null ? -10 - (text.hashCode() & 0xffffffffL) : -type;
        }
    }

    private final Callbacks callbacks;
    private List<Item> items = new ArrayList<>();

    LibraryList(Callbacks callbacks) {
        this.callbacks = callbacks;
        setHasStableIds(true);
    }

    void show(List<Item> next) {
        items = next;
        notifyDataSetChanged();
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    @Override
    public int getItemViewType(int position) {
        return items.get(position).type;
    }

    @Override
    public long getItemId(int position) {
        return items.get(position).id();
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
        Context context = parent.getContext();
        int margin = context.getResources().getDimensionPixelSize(R.dimen.screen_margin);
        View view;
        if (type == EXERCISE) {
            view = LayoutInflater.from(context).inflate(R.layout.item_exercise_choice, parent, false);
        } else if (type == HEADING) {
            view = PageUi.text(context, "", R.style.Text_Section);
            view.setPadding(margin, PageUi.dp(context, 20), margin, PageUi.dp(context, 4));
            ViewCompat.setAccessibilityHeading(view, true);
        } else {
            view = PageUi.column(context);
            view.setPadding(margin, PageUi.dp(context, 16), margin, 0);
        }
        view.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
        return new RecyclerView.ViewHolder(view) { };
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        Item item = items.get(position);
        if (item.type == EXERCISE) {
            bindExercise(holder.itemView, item);
        } else if (item.type == HEADING) {
            ((TextView) holder.itemView).setText(item.text);
        } else {
            LinearLayout column = (LinearLayout) holder.itemView;
            column.removeAllViews();
            fill(column, item.type);
        }
    }

    private void bindExercise(View view, Item item) {
        Context context = view.getContext();
        Exercise exercise = item.exercise;
        String taken = callbacks.taken(exercise);
        ExerciseRows.bind(view, exercise, taken != null ? taken : ExerciseRows.meta(context, exercise), item.text,
                callbacks.sign(exercise));
        view.setAlpha(taken == null ? 1 : .5f);
        view.setOnClickListener(tapped -> callbacks.onExercise(exercise));
        boolean picking = callbacks.isPicking();
        boolean chosen = callbacks.isChosen(exercise);
        view.setSelected(chosen);
        ViewCompat.setStateDescription(view, chosen ? context.getString(R.string.library_chosen) : null);
        ImageView sign = view.findViewById(R.id.choiceEnd);
        sign.setImageTintList(ColorStateList.valueOf(context.getColor(chosen ? R.color.text : R.color.text_muted)));
        View picture = view.findViewById(R.id.choiceThumb);
        picture.setOnClickListener(picking ? tapped -> callbacks.onPicture(exercise) : null);
        picture.setClickable(picking);
        picture.setImportantForAccessibility(picking ? View.IMPORTANT_FOR_ACCESSIBILITY_YES
                : View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        picture.setContentDescription(picking ? context.getString(R.string.gx_exercise_technique_of,
                ExerciseWords.name(context, exercise)) : null);
    }

    private void fill(LinearLayout column, int type) {
        Context context = column.getContext();
        if (type == EMPTY) {
            column.addView(PageUi.text(context, context.getString(R.string.gx_no_results_title), R.style.Text_Title));
            column.addView(PageUi.text(context, context.getString(R.string.gx_no_results_body), R.style.Text_Secondary));
            column.addView(PageUi.action(context, context.getString(R.string.gx_clear_filters), false,
                    callbacks::onClear));
        } else {
            column.addView(PageUi.action(context, context.getString(R.string.gx_how_fit_rated), false, () ->
                    new MaterialAlertDialogBuilder(context).setTitle(R.string.gx_how_fit_rated)
                            .setMessage(R.string.gx_fit_rubric).setPositiveButton(R.string.ok, null).show()));
        }
    }
}
