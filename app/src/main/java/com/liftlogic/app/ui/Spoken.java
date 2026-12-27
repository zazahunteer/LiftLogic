package com.liftlogic.app.ui;

import android.app.Dialog;
import android.icu.text.MeasureFormat;
import android.icu.util.Measure;
import android.icu.util.MeasureUnit;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** What TalkBack says where the text on the screen alone is not clear. */
final class Spoken {
    private Spoken() {
    }

    /**
     * A description made at the moment it is read. A text that changes every
     * second would interrupt the user if it were set on the view itself.
     */
    static void describe(View view, Supplier<CharSequence> words) {
        ViewCompat.setAccessibilityDelegate(view, new AccessibilityDelegateCompat() {
            @Override
            public void onInitializeAccessibilityNodeInfo(@NonNull View host,
                    @NonNull AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setContentDescription(words.get());
            }
        });
    }

    /** Says what a double tap does, in place of "activate". The click itself does not change. */
    static void clickLabel(View view, int label) {
        ViewCompat.replaceAccessibilityAction(view, AccessibilityActionCompat.ACTION_CLICK,
                view.getContext().getString(label), null);
    }

    /** TalkBack says this name when the sheet opens: its heading, or else its first words. */
    static void name(Dialog sheet, View content) {
        TextView heading = firstText(content, true);
        TextView title = heading != null ? heading : firstText(content, false);
        if (title != null) {
            sheet.setTitle(title.getText());
        }
    }

    private static TextView firstText(View view, boolean heading) {
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = firstText(group.getChildAt(i), heading);
                if (found != null) {
                    return found;
                }
            }
            return null;
        }
        boolean words = view instanceof TextView && !view.isClickable() && ((TextView) view).length() > 0;
        return words && (!heading || ViewCompat.isAccessibilityHeading(view)) ? (TextView) view : null;
    }

    /** "1 minute, 9 seconds" in the language of the app; "1:09" is read as a time of day. */
    static String duration(long seconds) {
        List<Measure> parts = new ArrayList<>();
        if (seconds >= 3600) {
            parts.add(new Measure(seconds / 3600, MeasureUnit.HOUR));
        }
        if (seconds % 3600 >= 60) {
            parts.add(new Measure(seconds % 3600 / 60, MeasureUnit.MINUTE));
        }
        if (seconds % 60 > 0 || parts.isEmpty()) {
            parts.add(new Measure(seconds % 60, MeasureUnit.SECOND));
        }
        return MeasureFormat.getInstance(AppLanguage.locale(), MeasureFormat.FormatWidth.WIDE)
                .formatMeasures(parts.toArray(new Measure[0]));
    }
}
