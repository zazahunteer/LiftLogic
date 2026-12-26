package com.liftlogic.app.ui;

import android.content.Context;
import android.content.pm.PackageManager;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.method.LinkMovementMethod;
import android.text.style.URLSpan;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import com.liftlogic.app.R;

/** "About LiftLogic": the version and what the app does. */
final class AboutDialog {

    private static final String PICTURES_URL = "https://repdb.co";

    private AboutDialog() {
    }

    /** The licence of the exercise pictures asks for a visible credit with a link. */
    static void show(Context context) {
        SpannableStringBuilder text = new SpannableStringBuilder(context.getString(R.string.about_text, version(context)));
        text.append("\n\n").append(context.getString(R.string.ux_about_pictures), new URLSpan(PICTURES_URL),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        AlertDialog dialog = new MaterialAlertDialogBuilder(context).setTitle(R.string.app_name)
                .setMessage(text).setPositiveButton(R.string.ok, null).show();
        TextView message = dialog.findViewById(android.R.id.message);
        if (message != null) {
            message.setMovementMethod(LinkMovementMethod.getInstance());
        }
    }

    private static String version(Context context) {
        try {
            return context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException impossible) {
            return "";
        }
    }
}
