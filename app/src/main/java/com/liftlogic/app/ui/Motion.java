package com.liftlogic.app.ui;

import android.animation.ValueAnimator;

/**
 * One place that decides whether the interface may animate. When the user
 * turns animations off in the system settings, every change happens at once.
 */
public final class Motion {
    private Motion() {
    }

    /** False when the system setting for animations is off. */
    public static boolean enabled() {
        return ValueAnimator.areAnimatorsEnabled();
    }
}
