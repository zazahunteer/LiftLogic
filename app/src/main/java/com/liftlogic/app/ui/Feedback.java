package com.liftlogic.app.ui;

import android.app.Activity;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.content.ContextCompat;

import com.google.android.material.snackbar.BaseTransientBottomBar;
import com.google.android.material.snackbar.Snackbar;
import com.liftlogic.app.R;

import java.lang.ref.WeakReference;
import java.util.function.Consumer;

/**
 * The one short message the app shows after an action: a compact neutral surface,
 * one icon, a few words and at most one truthful action (Undo, Retry).
 *
 * Rules it keeps for every screen:
 * - Only one message at a time. A new one replaces the old one, so fast taps never
 *   build a queue. The same text within 1.5 s is shown once.
 * - It is shown after the change is committed, never on the tap itself.
 * - Snackbar announces itself to TalkBack politely and does not take focus.
 * - With animations off it fades instead of sliding.
 * - A message that must survive a screen change (a sheet or editor that closes after
 *   saving) is handed over with {@link #postOnReturn} and shown by the next screen.
 * - Persistent problems are never only here; the screen also writes them next to the
 *   field or feature.
 */
public final class Feedback {

    /** What happened. Each kind has one icon and one small tint; the words carry the meaning. */
    public enum Kind {
        /** Committed, for example "Set logged". */
        SAVED(R.drawable.ic_fb_saved, R.color.success),
        /** Committed on this device only; the cloud copy follows later. */
        LOCAL(R.drawable.ic_fb_device, R.color.info),
        /** An exercise was replaced. */
        REPLACED(R.drawable.ic_fb_swap, R.color.text_secondary),
        /** Neutral information. */
        INFO(R.drawable.ic_fb_info, R.color.info),
        /** Could not save; the input is kept. */
        ERROR(R.drawable.ic_fb_error, R.color.danger);

        @DrawableRes final int icon;
        final int tint;

        Kind(int icon, int tint) {
            this.icon = icon;
            this.tint = tint;
        }
    }

    private static final long SAME_TEXT_WINDOW_MS = 1500;
    /** Long enough to read and reach the action. TalkBack users get Android's recommended time. */
    private static final int WITH_ACTION_MS = 6000;

    private static WeakReference<Snackbar> current = new WeakReference<>(null);
    private static String lastText;
    private static long lastShownAt;

    /** A message waiting for the next screen. */
    private static Kind pendingKind;
    private static String pendingText;
    private static int pendingAction;
    private static Consumer<BaseActivity> pendingRun;

    private Feedback() {
    }

    public static void show(Activity activity, Kind kind, @StringRes int text) {
        show(activity, anchorOf(activity), kind, activity.getString(text), 0, null);
    }

    public static void show(Activity activity, Kind kind, CharSequence text) {
        show(activity, anchorOf(activity), kind, text, 0, null);
    }

    /**
     * Shows the message at the bottom of the screen, in front of an open sheet.
     *
     * @param anchor a bar the message must stay above (bottom navigation, Resume, a
     *               Save bar, a text field), or null
     * @param action the label of the one action, or 0 for none
     * @param onAction what the action does; it must be truthful (it really undoes or retries)
     */
    public static void show(Activity activity, @Nullable View anchor, Kind kind, CharSequence text,
                            @StringRes int action, @Nullable Runnable onAction) {
        if (activity == null || activity.isFinishing()) {
            return;
        }
        View sheet = Sheets.front(activity);
        if (sheet != null) {
            show(sheet, null, kind, text, action, onAction);
        } else {
            show(activity.findViewById(android.R.id.content), anchor, kind, text, action, onAction);
        }
    }

    /** Something was changed or removed at once, and one tap takes it back. */
    static void undo(Activity activity, CharSequence text, Runnable takeBack) {
        show(activity, anchorOf(activity), Kind.SAVED, text, R.string.gx_undo, takeBack);
    }

    /** The bar at the bottom of the screen that a message must not cover, or null. */
    @Nullable
    private static View anchorOf(Activity activity) {
        return activity instanceof BaseActivity ? ((BaseActivity) activity).snackbarAnchor() : null;
    }

    /** The same, inside a given view: a sheet passes its own root so the message stays in front. */
    public static void show(View host, @Nullable View anchor, Kind kind, CharSequence text,
                            @StringRes int action, @Nullable Runnable onAction) {
        if (host == null) {
            return;
        }
        String plain = text.toString();
        long now = SystemClock.elapsedRealtime();
        Snackbar previous = current.get();
        if (plain.equals(lastText) && now - lastShownAt < SAME_TEXT_WINDOW_MS
                && previous != null && previous.isShownOrQueued()) {
            return;
        }
        if (previous != null) {
            previous.dismiss();
        }
        boolean hasAction = action != 0 && onAction != null;
        Snackbar bar = Snackbar.make(host, text, hasAction ? WITH_ACTION_MS : Snackbar.LENGTH_LONG);
        if (anchor != null && anchor.isShown()) {
            bar.setAnchorView(anchor);
        }
        if (!Motion.enabled()) {
            bar.setAnimationMode(BaseTransientBottomBar.ANIMATION_MODE_FADE);
        }
        TextView message = bar.getView().findViewById(com.google.android.material.R.id.snackbar_text);
        if (message != null) {
            Drawable icon = ContextCompat.getDrawable(host.getContext(), kind.icon);
            if (icon != null) {
                icon = icon.mutate();
                int size = Math.round(20 * host.getResources().getDisplayMetrics().density);
                icon.setBounds(0, 0, size, size);
                icon.setTint(host.getContext().getColor(kind.tint));
                message.setCompoundDrawablesRelative(icon, null, null, null);
                message.setCompoundDrawablePadding(Math.round(12 * host.getResources().getDisplayMetrics().density));
            }
            message.setMaxLines(3);
        }
        if (hasAction) {
            bar.setAction(action, view -> onAction.run());
        }
        bar.show();
        current = new WeakReference<>(bar);
        lastText = plain;
        lastShownAt = now;
    }

    /** Hides the message that is showing, for example when the user leaves the screen. */
    public static void clear() {
        Snackbar previous = current.get();
        if (previous != null) {
            previous.dismiss();
        }
        current = new WeakReference<>(null);
    }

    /** Keeps a message for the screen the user returns to after this one closes. */
    public static void postOnReturn(Kind kind, String text) {
        postOnReturn(kind, text, 0, null);
    }

    /** @param onAction gets the screen the message is shown on, so it can draw the result */
    static void postOnReturn(Kind kind, String text, @StringRes int action, @Nullable Consumer<BaseActivity> onAction) {
        pendingKind = kind;
        pendingText = text;
        pendingAction = action;
        pendingRun = onAction;
    }

    /** Shows a message handed over by a closed screen. Called by every screen when it resumes. */
    static void showPending(BaseActivity activity, @Nullable View anchor) {
        if (pendingText == null) {
            return;
        }
        Kind kind = pendingKind;
        String text = pendingText;
        Consumer<BaseActivity> run = pendingRun;
        pendingKind = null;
        pendingText = null;
        pendingRun = null;
        show(activity, anchor, kind, text, pendingAction, run == null ? null : () -> run.accept(activity));
    }
}
