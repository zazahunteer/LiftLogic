package com.liftlogic.app.ui;

import android.content.Context;
import android.content.res.Configuration;

/**
 * Builds the grouped rows used across the app: a section title, one shared
 * surface, and compact rows with a value on the right.
 */
public final class Rows {

    private Rows() {
    }

    /** True when a title and a value no longer fit side by side. */
    public static boolean isCompact(Context context) {
        Configuration config = context.getResources().getConfiguration();
        return config.fontScale > 1.3f || config.screenWidthDp < 340;
    }
}
