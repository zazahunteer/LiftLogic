package com.liftlogic.app.ui;

import android.content.res.ColorStateList;
import android.graphics.Color;

import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.liftlogic.app.R;

/**
 * Switches a button between the two looks of the design system at run time:
 * the lime primary button and the quiet secondary one. A screen may have many
 * buttons of the same kind, but only one of them is the main action right now.
 */
public final class ButtonStyles {

    private ButtonStyles() {
    }

    /**
     * @param primary true for the lime look (Button.Primary), false for the
     *                look of Button.Secondary
     */
    public static void setPrimary(MaterialButton button, boolean primary) {
        ColorStateList background = ContextCompat.getColorStateList(button.getContext(),
                primary ? R.color.button_primary_bg : R.color.button_secondary_bg);
        ColorStateList content = ContextCompat.getColorStateList(button.getContext(),
                primary ? R.color.button_primary_text : R.color.button_secondary_text);
        button.setBackgroundTintList(background);
        button.setTextColor(content);
        button.setIconTint(content);
    }

    /** The look of Button.Ghost: only words, for a button that was the main one in another state of the screen. */
    static void setGhost(MaterialButton button) {
        ColorStateList content = ColorStateList.valueOf(button.getContext().getColor(R.color.text));
        button.setBackgroundTintList(ColorStateList.valueOf(Color.TRANSPARENT));
        button.setTextColor(content);
        button.setIconTint(content);
    }
}
