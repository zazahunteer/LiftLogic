package com.liftlogic.app.ui;

import android.view.LayoutInflater;
import android.view.ViewGroup;
import android.widget.CompoundButton;

import com.liftlogic.app.R;

import java.util.ArrayList;
import java.util.List;

/**
 * Helpers for groups of chips that can be switched on and off.
 * Every chip carries a tag: the value it stands for.
 */
public final class Chips {

    private Chips() {
    }

    /** Adds one chip to the group and returns it. */
    public static CompoundButton add(ViewGroup group, String text, Object tag, boolean checked) {
        CompoundButton chip = (CompoundButton) LayoutInflater.from(group.getContext())
                .inflate(R.layout.item_chip, group, false);
        chip.setText(text);
        chip.setTag(tag);
        chip.setChecked(checked);
        group.addView(chip);
        return chip;
    }

    /** The tags of all chips that are switched on, in screen order. */
    public static List<Object> checkedTags(ViewGroup group) {
        List<Object> tags = new ArrayList<>();
        for (int i = 0; i < group.getChildCount(); i++) {
            CompoundButton chip = (CompoundButton) group.getChildAt(i);
            if (chip.isChecked()) {
                tags.add(chip.getTag());
            }
        }
        return tags;
    }
}
