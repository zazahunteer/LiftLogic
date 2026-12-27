package com.liftlogic.app.ui;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.liftlogic.app.R;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.data.ExerciseMedia;
import com.liftlogic.app.ui.views.AspectFrameLayout;

import java.util.ArrayList;
import java.util.List;

/**
 * The start and the second position of an exercise, next to each other and never cropped.
 * A tap on a picture opens both large. An exercise without files gets the pictogram of its equipment.
 */
final class ExercisePictures {
    private static final int GAP_DP = 12;
    private static final int SMALL_TILE_DP = 88;
    /** Two tiles share a phone. On a tablet they would fill the whole screen. */
    private static final int MAX_TILE_DP = 260;

    /** One picture with the words under it. */
    private static final class Shot {
        final Bitmap picture;
        final String caption;
        final String spoken;

        Shot(Bitmap picture, String caption, String spoken) {
            this.picture = picture;
            this.caption = caption;
            this.spoken = spoken;
        }
    }

    private ExercisePictures() {
    }

    /** Adds the pictures, or the small pictogram when there are none. */
    static void add(ViewGroup parent, Exercise exercise) {
        Context context = parent.getContext();
        List<Shot> shots = shots(context, exercise);
        if (shots.isEmpty()) {
            int side = PageUi.dp(context, SMALL_TILE_DP);
            ImageView tile = tile(context);
            tile.setScaleType(ImageView.ScaleType.CENTER);
            tile.setImageResource(ExerciseRows.pictogram(exercise.getEquipment()));
            tile.setColorFilter(context.getColor(R.color.text_muted));
            tile.setContentDescription(Labels.of(context, exercise.getEquipment()));
            parent.addView(tile, new LinearLayout.LayoutParams(side, side));
            return;
        }
        LinearLayout row = new LinearLayout(context);
        row.setBaselineAligned(false);
        for (Shot shot : shots) {
            LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(0, -2, 1);
            place.setMarginStart(row.getChildCount() == 0 ? 0 : PageUi.dp(context, GAP_DP));
            row.addView(column(context, shot, () -> showLarge(context, exercise)), place);
        }
        if (shots.size() == 1) {
            // One picture keeps the size it has next to another one.
            LinearLayout.LayoutParams rest = new LinearLayout.LayoutParams(0, 0, 1);
            rest.setMarginStart(PageUi.dp(context, GAP_DP));
            row.addView(new View(context), rest);
        }
        parent.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    private static List<Shot> shots(Context context, Exercise exercise) {
        List<Shot> shots = new ArrayList<>();
        ExerciseMedia.Item media = ExerciseMedia.of(context, exercise.getId());
        if (media == null || !media.hasStills()) {
            return shots;
        }
        String name = ExerciseWords.name(context, exercise);
        String second = context.getString(word(media.position));
        String first = context.getString(R.string.gx_start);
        if (media.finish == null) {
            add(context, shots, media.start, media.onlySecond ? second : first, name, media.onlySecond ? second : first);
            return shots;
        }
        add(context, shots, media.start, context.getString(R.string.ux_picture_numbered, 1, first), name, first);
        add(context, shots, media.finish, context.getString(R.string.ux_picture_numbered, 2, second), name, second);
        return shots;
    }

    private static void add(Context context, List<Shot> shots, String asset, String caption, String name, String position) {
        Bitmap picture = ExerciseMedia.decode(context, asset, context.getResources().getDisplayMetrics().widthPixels / 2);
        if (picture != null) {
            shots.add(new Shot(picture, caption, context.getString(R.string.gx_still_description, name,
                    position.toLowerCase(AppLanguage.locale()))));
        }
    }

    private static int word(ExerciseMedia.Position position) {
        switch (position) {
            case BOTTOM:
                return R.string.ux_position_bottom;
            case TOP:
                return R.string.ux_position_top;
            case SQUEEZE:
                return R.string.ux_position_squeeze;
            default:
                return R.string.ux_position_end;
        }
    }

    private static View column(Context context, Shot shot, Runnable open) {
        LinearLayout column = PageUi.column(context);
        AspectFrameLayout frame = new AspectFrameLayout(context, null);
        frame.setAspect(1);
        frame.setMaxHeight(PageUi.dp(context, MAX_TILE_DP));
        ImageView picture = tile(context);
        picture.setImageBitmap(shot.picture);
        frame.addView(picture, new ViewGroup.LayoutParams(-1, -1));
        column.addView(frame, new LinearLayout.LayoutParams(-1, -2));
        TextView caption = PageUi.text(context, shot.caption, R.style.Text_Secondary);
        caption.setGravity(Gravity.CENTER);
        caption.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        column.addView(caption);
        column.setContentDescription(shot.spoken);
        if (open != null) {
            column.setOnClickListener(view -> open.run());
            Spoken.clickLabel(column, R.string.ux_picture_open);
        }
        return column;
    }

    private static ImageView tile(Context context) {
        ImageView tile = new ImageView(context);
        tile.setBackgroundResource(R.drawable.bg_media_tile);
        tile.setClipToOutline(true);
        tile.setScaleType(ImageView.ScaleType.CENTER_CROP);
        tile.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return tile;
    }

    /** Both pictures as large as the screen allows, one under the other. */
    private static void showLarge(Context context, Exercise exercise) {
        Dialog dialog = new Dialog(context, R.style.Theme_LiftLogic);
        LinearLayout page = PageUi.column(context);
        int margin = context.getResources().getDimensionPixelSize(R.dimen.screen_margin);
        page.setPadding(margin, margin, margin, margin);
        ImageButton close = new ImageButton(context);
        close.setImageResource(R.drawable.ic_close);
        close.setColorFilter(context.getColor(R.color.text));
        close.setBackgroundResource(R.drawable.bg_circle_surface);
        close.setContentDescription(context.getString(R.string.gx_close));
        close.setOnClickListener(view -> dialog.dismiss());
        int touch = context.getResources().getDimensionPixelSize(R.dimen.touch_target);
        LinearLayout.LayoutParams closePlace = new LinearLayout.LayoutParams(touch, touch);
        closePlace.gravity = Gravity.END;
        closePlace.bottomMargin = PageUi.dp(context, GAP_DP);
        page.addView(close, closePlace);
        for (Shot shot : shots(context, exercise)) {
            ImageView picture = tile(context);
            picture.setAdjustViewBounds(true);
            picture.setImageBitmap(shot.picture);
            picture.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            picture.setContentDescription(shot.spoken);
            page.addView(picture, new LinearLayout.LayoutParams(-1, -2));
            TextView caption = PageUi.text(context, shot.caption, R.style.Text_Title);
            caption.setGravity(Gravity.CENTER);
            page.addView(caption);
        }
        ScrollView scroll = new ScrollView(context);
        scroll.setBackgroundResource(R.drawable.bg_canvas_flat);
        scroll.addView(page);
        dialog.setContentView(scroll);
        SystemBars.padTopAndBottom(scroll);
        dialog.show();
    }
}
