package com.liftlogic.app.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.liftlogic.app.R;

/**
 * Draws the account avatar the same way everywhere: the user's photo when
 * there is one, otherwise their initials, otherwise a neutral person icon.
 */
public final class Avatars {

    private Avatars() {
    }

    public static void bind(Context context, ImageView image, TextView initials, @Nullable String name,
                            @Nullable Bitmap photo) {
        String letters = name == null ? "" : LeaderboardAdapter.initialsOf(name);
        if (photo != null) {
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setPadding(0, 0, 0, 0);
            image.setImageBitmap(photo);
            image.setImageTintList(null);
            initials.setVisibility(View.GONE);
        } else if (!letters.isEmpty()) {
            image.setImageDrawable(null);
            initials.setText(letters);
            initials.setVisibility(View.VISIBLE);
        } else {
            int width = image.getLayoutParams().width;
            int size = width > 0 ? width : context.getResources().getDimensionPixelSize(R.dimen.avatar);
            int pad = Math.round(size * 0.22f);
            image.setPadding(pad, pad, pad, pad);
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            image.setImageResource(R.drawable.ic_person);
            image.setImageTintList(ColorStateList.valueOf(context.getColor(R.color.text_secondary)));
            initials.setVisibility(View.GONE);
        }
    }
}
