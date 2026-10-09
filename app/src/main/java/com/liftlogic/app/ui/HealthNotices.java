package com.liftlogic.app.ui;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.view.ViewCompat;

import com.liftlogic.app.R;

/**
 * Persistent, inline health notices. They are written into the screen (never only a
 * snackbar) and they are separate from any readiness score.
 *
 * The urgent branch interrupts routine readiness messaging. It does not guess a phone
 * number: it opens the phone's own dialer, where the user types the local emergency
 * number, and it links to MedlinePlus's list of emergency warning signs. Its wording is
 * based on that guidance and is flagged as not clinically reviewed for this app.
 */
public final class HealthNotices {

    /** MedlinePlus (U.S. National Library of Medicine): "Recognizing medical emergencies". */
    static final String MEDLINEPLUS_EMERGENCY = "https://medlineplus.gov/ency/article/001927.htm";

    private HealthNotices() {
    }

    public static View urgent(Context context) {
        LinearLayout block = notice(context, R.drawable.ic_fb_error, R.color.danger,
                context.getString(R.string.gx_urgent_title), context.getString(R.string.gx_urgent_body));
        block.setBackgroundResource(R.drawable.bg_notice_urgent);
        block.addView(PageUi.action(context, context.getString(R.string.gx_urgent_call), true, () -> {
            try {
                context.startActivity(new Intent(Intent.ACTION_DIAL));
            } catch (ActivityNotFoundException noDialer) {
                // A device without a dialer still shows the instructions above.
            }
        }));
        block.addView(PageUi.action(context, context.getString(R.string.gx_urgent_signs), false, () -> {
            try {
                context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(MEDLINEPLUS_EMERGENCY)));
            } catch (ActivityNotFoundException noBrowser) {
                // The instructions above stay on screen.
            }
        }));
        block.addView(PageUi.text(context, context.getString(R.string.gx_urgent_review_note), R.style.Text_Caption));
        block.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_ASSERTIVE);
        return block;
    }

    /** A quieter persistent notice: illness or pain. */
    public static View warning(Context context, String title, String body) {
        LinearLayout block = notice(context, R.drawable.ic_fb_info, R.color.warning, title, body);
        block.setBackgroundResource(R.drawable.bg_group);
        return block;
    }

    private static LinearLayout notice(Context context, int icon, int tint, String title, String body) {
        LinearLayout block = PageUi.column(context);
        int pad = context.getResources().getDimensionPixelSize(R.dimen.card_padding);
        block.setPadding(pad, pad, pad, pad);
        LinearLayout head = new LinearLayout(context);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView image = new ImageView(context);
        image.setImageResource(icon);
        image.setColorFilter(context.getColor(tint));
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        int size = PageUi.dp(context, 22);
        head.addView(image, new LinearLayout.LayoutParams(size, size));
        TextView heading = PageUi.text(context, title, R.style.Text_Section);
        heading.setPaddingRelative(PageUi.dp(context, 10), 0, 0, 0);
        ViewCompat.setAccessibilityHeading(heading, true);
        head.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        block.addView(head);
        block.addView(PageUi.text(context, body, R.style.Text_Body));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = PageUi.dp(context, 12);
        block.setLayoutParams(params);
        return block;
    }
}
