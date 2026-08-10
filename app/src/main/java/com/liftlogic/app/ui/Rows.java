package com.liftlogic.app.ui;

import android.content.Context;
import android.content.res.Configuration;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.view.ViewCompat;

import com.liftlogic.app.R;

/**
 * Builds the grouped rows used across the app: a section title, one shared
 * surface, and compact rows with a value on the right.
 */
public final class Rows {

    private Rows() {
    }

    /** A section heading. Sections are further apart than the rows inside them. */
    public static TextView section(ViewGroup parent, CharSequence title) {
        Context context = parent.getContext();
        TextView heading = new TextView(context);
        heading.setTextAppearance(R.style.Text_Section);
        PageUi.fitLineHeight(heading);
        heading.setText(title);
        ViewCompat.setAccessibilityHeading(heading, true);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = context.getResources().getDimensionPixelSize(R.dimen.section_gap);
        params.bottomMargin = context.getResources().getDimensionPixelSize(R.dimen.space_s);
        parent.addView(heading, params);
        return heading;
    }

    /** An empty shared surface. Rows are added to it with {@link #add}. */
    public static LinearLayout group(ViewGroup parent) {
        LinearLayout group = newGroup(parent.getContext());
        parent.addView(group, new LinearLayout.LayoutParams(-1, -2));
        return group;
    }

    /** A group with some air above it, when no heading separates it from what comes before. */
    static LinearLayout nextGroup(ViewGroup parent) {
        LinearLayout group = group(parent);
        ((LinearLayout.LayoutParams) group.getLayoutParams()).topMargin = PageUi.dp(parent.getContext(), 12);
        return group;
    }

    public static LinearLayout newGroup(Context context) {
        LinearLayout group = new LinearLayout(context);
        group.setOrientation(LinearLayout.VERTICAL);
        group.setBackgroundResource(R.drawable.bg_group);
        group.setClipToOutline(true);
        group.setDividerDrawable(context.getDrawable(R.drawable.divider_row));
        group.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);
        return group;
    }

    /**
     * Adds a row.
     * @param icon a drawable, or 0 for no icon
     * @param subtitle a line under the title, or null
     * @param value the value on the right, or null
     * @param action what a tap does, or null for a row that only shows information
     */
    public static View add(ViewGroup group, int icon, CharSequence title, CharSequence subtitle,
            CharSequence value, Runnable action) {
        View row = create(group, icon, title, subtitle, value, action);
        group.addView(row);
        return row;
    }

    public static View create(ViewGroup parent, int icon, CharSequence title, CharSequence subtitle,
            CharSequence value, Runnable action) {
        Context context = parent.getContext();
        View row = LayoutInflater.from(context).inflate(R.layout.item_value_row, parent, false);
        ((TextView) row.findViewById(R.id.rowTitle)).setText(title);
        boolean hasValue = value != null && value.length() > 0;
        if (hasValue && isCompact(context)) {
            subtitle = subtitle == null || subtitle.length() == 0 ? value : value + "\n" + subtitle;
            value = null;
        }
        setOptional(row.findViewById(R.id.rowSubtitle), subtitle);
        TextView valueView = row.findViewById(R.id.rowValue);
        setOptional(valueView, value);
        // A long value may take at most about half of the row, so the title stays readable.
        valueView.setMaxWidth(context.getResources().getDisplayMetrics().widthPixels * 45 / 100);
        if (icon != 0) {
            ImageView iconView = row.findViewById(R.id.rowIcon);
            iconView.setImageResource(icon);
            iconView.setColorFilter(context.getColor(R.color.text_secondary));
            iconView.setVisibility(View.VISIBLE);
        }
        if (action != null) {
            row.findViewById(R.id.rowChevron).setVisibility(View.VISIBLE);
            TypedValue ripple = new TypedValue();
            context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);
            row.setBackgroundResource(ripple.resourceId);
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(view -> action.run());
        }
        return row;
    }

    /** True when a title and a value no longer fit side by side. */
    public static boolean isCompact(Context context) {
        Configuration config = context.getResources().getConfiguration();
        return config.fontScale > 1.3f || config.screenWidthDp < 340;
    }

    private static void setOptional(TextView view, CharSequence text) {
        boolean present = text != null && text.length() > 0;
        view.setText(present ? text : "");
        view.setVisibility(present ? View.VISIBLE : View.GONE);
    }
}
