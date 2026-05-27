package com.liftlogic.app.ui;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import com.liftlogic.app.R;
import com.liftlogic.app.core.model.SetEntry;

import java.util.function.Consumer;

/** The kind of a set: working, warm-up, drop set or to failure. One tap chooses it. */
final class SetTypePicker {
    private static final String[] TYPES = {SetEntry.TYPE_WORK, SetEntry.TYPE_WARMUP, SetEntry.TYPE_DROP,
            SetEntry.TYPE_FAILURE};
    private static final int[] LABELS = {R.string.set_type_work, R.string.set_type_warm_up,
            R.string.set_type_drop, R.string.set_type_failure};
    /** Short, so all four choices fit in one line of the sheet. */
    private static final int[] CHIP_LABELS = {R.string.set_type_work, R.string.set_type_warm_up,
            R.string.set_chip_drop, R.string.set_chip_failure};

    SetTypePicker(ViewGroup parent, String now, Consumer<String> chosen) {
        Context context = parent.getContext();
        ChipGroup chips = new ChipGroup(context);
        chips.setSingleSelection(true);
        chips.setSelectionRequired(true);
        chips.setChipSpacingHorizontal(PageUi.dp(context, 8));
        for (int i = 0; i < TYPES.length; i++) {
            Chip chip = (Chip) LayoutInflater.from(context).inflate(R.layout.item_chip, chips, false);
            chip.setId(View.generateViewId());
            chip.setText(CHIP_LABELS[i]);
            chip.setContentDescription(context.getString(LABELS[i]));
            chip.setTag(TYPES[i]);
            chip.setChecked(TYPES[i].equals(now == null ? SetEntry.TYPE_WORK : now));
            chips.addView(chip);
        }
        chips.setOnCheckedStateChangeListener((group, checked) -> {
            if (!checked.isEmpty()) {
                chosen.accept((String) group.findViewById(checked.get(0)).getTag());
            }
        });
        parent.addView(chips);
    }

    /** The name of a kind that needs a word next to the set, or null for a usual working set. */
    static String name(Context context, String type) {
        for (int i = 1; i < TYPES.length; i++) {
            if (TYPES[i].equals(type)) {
                return context.getString(LABELS[i]);
            }
        }
        return null;
    }

    /** The reps left are a question only for a set that can have some left. */
    static boolean asksEffort(String type) {
        return !SetEntry.TYPE_WARMUP.equals(type) && !SetEntry.TYPE_FAILURE.equals(type);
    }
}
