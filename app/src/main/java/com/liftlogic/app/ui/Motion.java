package com.liftlogic.app.ui;

import android.animation.ValueAnimator;
import android.view.View;

/**
 * One place that decides whether the interface may animate. When the user
 * turns animations off in the system settings, every change happens at once.
 */
public final class Motion {

    private static final long FADE_MILLIS = 140;

    private Motion() {
    }

    /** False when the system setting for animations is off. */
    public static boolean enabled() {
        return ValueAnimator.areAnimatorsEnabled();
    }

    /** A short fade in. A new call replaces a running one, so fast taps never queue up. */
    public static void fadeIn(View view) {
        view.animate().cancel();
        if (!enabled()) {
            view.setAlpha(1f);
            return;
        }
        view.setAlpha(0f);
        view.animate().alpha(1f).setDuration(FADE_MILLIS).start();
    }
}
