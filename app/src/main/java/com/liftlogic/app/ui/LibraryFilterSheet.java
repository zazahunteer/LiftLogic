package com.liftlogic.app.ui;

import android.app.Activity;
import android.content.res.Configuration;
import android.view.Gravity;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.util.Consumer;
import androidx.core.view.ViewCompat;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.LibraryFilter;
import com.liftlogic.app.core.model.Equipment;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.ExerciseInfo;
import com.liftlogic.app.core.model.ExerciseLibrary;
import com.liftlogic.app.core.model.MovementPattern;
import com.liftlogic.app.core.model.MuscleRegion;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The library's filters as a bottom sheet: Muscle, Equipment and Movement pattern, each a
 * section that can be closed. The choices are a draft: "Show N exercises" applies them with
 * the real count for the current search, Clear all empties the draft, and Cancel, Back or a
 * swipe throw the draft away. Only values that occur in the catalog are offered.
 */
final class LibraryFilterSheet {
    /** Movement patterns shown before "Show all patterns": the most common ones. */
    private static final int PATTERNS_SHOWN = 8;

    private final BaseActivity activity;
    private final LibraryFilter draft;
    private final String query;
    private final Consumer<LibraryFilter> onApply;
    private final BottomSheetDialog dialog;
    private final int margin;
    private final List<CompoundButton> chips = new ArrayList<>();
    private MaterialButton clear;
    private MaterialButton apply;

    private LibraryFilterSheet(BaseActivity activity, LibraryFilter draft, String query, Consumer<LibraryFilter> onApply) {
        this.activity = activity;
        this.draft = draft;
        this.query = query;
        this.onApply = onApply;
        dialog = new BottomSheetDialog(activity);
        margin = activity.getResources().getDimensionPixelSize(R.dimen.screen_margin);
    }

    static void show(BaseActivity activity, LibraryFilter applied, String query, Consumer<LibraryFilter> onApply) {
        new LibraryFilterSheet(activity, applied.copy(), query, onApply).open();
    }

    /** On a narrow screen or with large text, the button gets its own line under Search. */
    static void placeButton(Activity activity) {
        Configuration config = activity.getResources().getConfiguration();
        if (config.screenWidthDp >= 360 && config.fontScale < 1.3f) {
            return;
        }
        LinearLayout row = activity.findViewById(R.id.librarySearchRow);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setGravity(Gravity.START);
        activity.findViewById(R.id.librarySearchBox).setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
        params.topMargin = PageUi.dp(activity, 4);
        activity.findViewById(R.id.libraryFilters).setLayoutParams(params);
    }

    private void open() {
        LinearLayout root = PageUi.column(activity);
        int height = Math.round(activity.getResources().getDisplayMetrics().heightPixels * .86f);
        root.setLayoutParams(new LinearLayout.LayoutParams(-1, height));
        addHeader(root);

        NestedScrollView scroll = new NestedScrollView(activity);
        LinearLayout body = PageUi.column(activity);
        body.setPadding(margin, 0, margin, PageUi.dp(activity, 16));
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        addActions(root);

        addMuscles(body);
        addEquipment(body);
        addPatterns(body);
        body.addView(PageUi.text(activity, activity.getString(R.string.gx_filters_logic), R.style.Text_Caption));
        clear.setOnClickListener(view -> {
            draft.clear();
            for (CompoundButton chip : chips) {
                chip.setChecked(false);
            }
            update();
        });
        update();

        Sheets.fill(dialog, root);
        BottomSheetBehavior<?> behavior = dialog.getBehavior();
        behavior.setSkipCollapsed(true);
        behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
        behavior.setMaxWidth(PageUi.dp(activity, 600));
        dialog.show();
    }

    private void addHeader(LinearLayout root) {
        LinearLayout header = new LinearLayout(activity);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPaddingRelative(margin, PageUi.dp(activity, 12), PageUi.dp(activity, 4), 0);
        TextView title = PageUi.text(activity, activity.getString(R.string.gx_filters), R.style.Text_Section);
        ViewCompat.setAccessibilityHeading(title, true);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        clear = plainButton();
        clear.setText(R.string.gx_clear_all);
        header.addView(clear);
        root.addView(header);
    }

    private void addActions(LinearLayout root) {
        LinearLayout bar = new LinearLayout(activity);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundResource(R.drawable.bg_bottom_bar);
        bar.setPadding(margin, PageUi.dp(activity, 12), margin, PageUi.dp(activity, 12));
        MaterialButton cancel = PageUi.action(activity, activity.getString(R.string.gx_cancel), false, dialog::cancel);
        apply = PageUi.action(activity, "", true, () -> {
            onApply.accept(draft.copy());
            dialog.dismiss();
        });
        LinearLayout.LayoutParams cancelParams = new LinearLayout.LayoutParams(-2, -2);
        cancelParams.setMarginEnd(PageUi.dp(activity, 12));
        bar.addView(cancel, cancelParams);
        bar.addView(apply, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(bar);
        SystemBars.padBottom(bar);
    }

    private MaterialButton plainButton() {
        MaterialButton button = new MaterialButton(activity, null, androidx.appcompat.R.attr.borderlessButtonStyle);
        button.setTextColor(activity.getColor(R.color.text));
        button.setMinHeight(PageUi.dp(activity, 48));
        return button;
    }

    private void update() {
        int found = draft.apply(ExerciseCatalog.all(), item -> ExerciseWords.matches(activity, item, query)).size();
        apply.setText(found == 0 ? activity.getString(R.string.gx_show_none)
                : activity.getResources().getQuantityString(R.plurals.gx_show_results, found, found));
        apply.setEnabled(found > 0);
        clear.setEnabled(!draft.isEmpty());
    }

    /** The regions that at least one exercise works. */
    private void addMuscles(LinearLayout body) {
        ChipGroup group = section(body, activity.getString(R.string.gx_filter_muscle), true);
        for (MuscleRegion region : MuscleRegion.values()) {
            if (usedRegion(region)) {
                addChip(group, Labels.of(activity, region), draft.regions, region);
            }
        }
    }

    /** The kinds the catalog uses. */
    private void addEquipment(LinearLayout body) {
        ChipGroup group = section(body, activity.getString(R.string.gx_filter_equipment), true);
        for (Equipment item : Equipment.values()) {
            if (usedEquipment(item)) {
                addChip(group, Labels.of(activity, item), draft.equipment, item);
            }
        }
    }

    /** Real patterns only (never body regions), the most common first. */
    private void addPatterns(LinearLayout body) {
        ChipGroup group = section(body, activity.getString(R.string.gx_filter_pattern), true);
        List<MovementPattern> order = patternsByUse();
        List<View> extra = new ArrayList<>();
        boolean hiddenChosen = false;
        for (int i = 0; i < order.size(); i++) {
            CompoundButton chip = addChip(group, Labels.of(activity, order.get(i)), draft.patterns, order.get(i));
            if (i >= PATTERNS_SHOWN) {
                extra.add(chip);
                hiddenChosen |= draft.patterns.contains(order.get(i));
            }
        }
        if (!extra.isEmpty()) {
            addMore((LinearLayout) group.getParent(), extra, hiddenChosen);
        }
    }

    private void addMore(LinearLayout section, List<View> extra, boolean open) {
        MaterialButton more = plainButton();
        boolean[] showing = {open};
        Runnable sync = () -> {
            for (View chip : extra) {
                chip.setVisibility(showing[0] ? View.VISIBLE : View.GONE);
            }
            more.setText(showing[0] ? R.string.gx_show_fewer : R.string.gx_show_all_patterns);
        };
        more.setOnClickListener(view -> {
            showing[0] = !showing[0];
            sync.run();
        });
        sync.run();
        section.addView(more, new LinearLayout.LayoutParams(-2, -2));
    }

    /** A titled section that can be closed; returns the chip group inside it. */
    private static ChipGroup section(LinearLayout body, String title, boolean open) {
        LinearLayout content = PageUi.column(body.getContext());
        ChipGroup group = new ChipGroup(body.getContext());
        content.addView(group, new LinearLayout.LayoutParams(-1, -2));
        ExerciseContent.addDisclosure(body, title, content, open);
        return group;
    }

    /** A chip that puts its value into the chosen ones, or takes it out. */
    private <T> CompoundButton addChip(ChipGroup group, String label, Collection<T> chosen, T value) {
        CompoundButton chip = Chips.add(group, label, null, chosen.contains(value));
        chip.setOnCheckedChangeListener((button, isChecked) -> {
            if (!isChecked) {
                chosen.remove(value);
            } else if (!chosen.contains(value)) {
                chosen.add(value);
            }
            update();
        });
        chips.add(chip);
        return chip;
    }

    private static boolean usedRegion(MuscleRegion region) {
        for (ExerciseInfo info : ExerciseLibrary.all()) {
            if (info.involves(region)) {
                return true;
            }
        }
        return false;
    }

    private static boolean usedEquipment(Equipment item) {
        for (Exercise exercise : ExerciseCatalog.all()) {
            if (exercise.getEquipment() == item) {
                return true;
            }
        }
        return false;
    }

    private static List<MovementPattern> patternsByUse() {
        Map<MovementPattern, Integer> uses = new EnumMap<>(MovementPattern.class);
        for (ExerciseInfo info : ExerciseLibrary.all()) {
            Integer before = uses.get(info.pattern);
            uses.put(info.pattern, before == null ? 1 : before + 1);
        }
        List<MovementPattern> order = new ArrayList<>(uses.keySet());
        // Most used first; the enum order breaks ties, so the list is the same every time.
        order.sort((a, b) -> uses.get(a).equals(uses.get(b)) ? a.compareTo(b) : uses.get(b) - uses.get(a));
        return order;
    }
}
