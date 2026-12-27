package com.liftlogic.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.content.res.AppCompatResources;
import androidx.core.view.OneShotPreDrawListener;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.ProgressData;
import com.liftlogic.app.core.model.StrengthRecord;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.data.AccountData;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.DataCallback;
import com.liftlogic.app.data.Prefs;
import com.liftlogic.app.data.ProfilePhotoStore;
import com.liftlogic.app.data.ProgressFilters;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/**
 * Everything about the person and the app that is not training, in a window that grows out of the avatar.
 * Every row opens the one place where its value is changed. The window stays open under that screen and
 * draws itself again on return.
 */
final class AccountWindow implements ZoomWindow.Page {
    /** Asks the main screen to open this window, for example from an old link to the account. */
    static final String EXTRA_ACCOUNT = "account";
    private static final String SINCE = "MMMM yyyy";
    private static final int ACTIVITY_DAYS = 28;

    private final MainActivity activity;
    private final View avatar;
    private ZoomWindow window;
    /** The window belongs on the screen and waits for the first picture of the page under it. */
    private boolean waiting;
    private View content;
    private View circle;

    /** @param avatar the control in the header of the main screen */
    AccountWindow(MainActivity activity, View avatar) {
        this.activity = activity;
        this.avatar = avatar;
        avatar.setOnClickListener(view -> open(false));
    }

    private void open(boolean still) {
        if (window == null || !window.isOpen(true)) {
            window = ZoomWindow.open(activity, avatar, avatar.findViewById(R.id.headerAvatarPhoto), this, still);
        } else if (!window.isOpen(false)) {
            // Tapped again while it was going away: it comes back from where it is.
            window.turnAround();
        }
    }

    /**
     * Opens the window over a finished page. A screen that is still being made is drawn first, without the
     * window: a layer over the whole screen must never be the reason that nothing under it answers.
     */
    private void openWhenDrawn() {
        if (avatar.isLaidOut()) {
            open(true);
            return;
        }
        waiting = true;
        // The next message comes after the picture that is about to be drawn.
        OneShotPreDrawListener.add(avatar, () -> avatar.post(() -> {
            if (waiting && !activity.isDestroyed()) {
                waiting = false;
                open(true);
            }
        }));
    }

    /** Opens the window when the intent asks for it. It asks once: turning the phone is not a new question. */
    void openIfAsked(Intent intent) {
        if (intent.getBooleanExtra(EXTRA_ACCOUNT, false)) {
            intent.removeExtra(EXTRA_ACCOUNT);
            openWhenDrawn();
        }
    }

    void save(Bundle state) {
        state.putBoolean(EXTRA_ACCOUNT, waiting || window != null && window.isOpen(false));
    }

    /** The screen was made again, for example with another language. The window was open and stays open. */
    void restore(Bundle state) {
        if (state != null && state.getBoolean(EXTRA_ACCOUNT)) {
            openWhenDrawn();
        }
    }

    void forget() {
        if (window != null) {
            window.forget();
        }
    }

    /** The main screen is back in front: a name, a photo or a unit may be new. */
    void refreshIfOpen() {
        if (window != null && window.isOpen(false)) {
            refresh();
        }
    }

    @Override
    public CharSequence title() {
        return activity.getString(R.string.account_title);
    }

    @Override
    public View create(ViewGroup parent) {
        content = activity.getLayoutInflater().inflate(R.layout.view_account, parent, false);
        content.findViewById(R.id.changePhoto).setOnClickListener(view ->
                activity.startActivity(PersonalDetailsActivity.intent(activity, true)));
        content.findViewById(R.id.personalDetails).setOnClickListener(view -> open("personal"));
        refresh();
        loadRecords();
        return content;
    }

    /** The number of records is asked for once, when nobody has asked in this session. */
    private void loadRecords() {
        if (AppData.get().strength().cached() != null) {
            return;
        }
        AppData.get().strength().load(new DataCallback<List<StrengthRecord>>() {
            @Override
            public void onSuccess(List<StrengthRecord> records) {
                if (AppData.get().getProfile() != null) {
                    drawShortcuts();
                }
            }

            @Override
            public void onError(Exception error) {
                // The shortcut stays without a number, and the page behind it says what is wrong.
            }
        });
    }

    @Override
    public View place() {
        return content.findViewById(R.id.changePhoto);
    }

    @Override
    public View circle(ViewGroup parent) {
        circle = activity.getLayoutInflater().inflate(R.layout.view_account_circle, parent, false);
        bindPhoto(circle);
        return circle;
    }

    @Override
    public void refresh() {
        UserProfile profile = AppData.get().getProfile();
        if (content == null || profile == null) {
            return;
        }
        drawPerson(profile);
        drawShortcuts();
        LinearLayout sections = content.findViewById(R.id.profileSections);
        sections.removeAllViews();
        drawTraining(sections, profile);
        drawPersonal(sections, profile);
        drawPreferences(sections);
        LinearLayout leave = Rows.group(sections);
        ((LinearLayout.LayoutParams) leave.getLayoutParams()).topMargin =
                activity.getResources().getDimensionPixelSize(R.dimen.section_gap);
        Rows.add(leave, 0, activity.getString(R.string.logout), profile.getEmail(), null, this::askToSignOut);
    }

    /** The photo, the name and since when this person trains. The date is shown only when it is a fact. */
    private void drawPerson(UserProfile profile) {
        ((TextView) content.findViewById(R.id.profileName)).setText(nameOf(profile));
        long first = firstWorkoutMillis();
        long since = first > 0 ? first : profile.getCreatedAt();
        TextView line = content.findViewById(R.id.profileContext);
        line.setVisibility(since > 0 ? View.VISIBLE : View.GONE);
        if (since > 0) {
            line.setText(activity.getString(first > 0 ? R.string.rd_training_since : R.string.rd_member_since,
                    AppLanguage.date(SINCE).format(Instant.ofEpochMilli(since).atZone(ZoneId.systemDefault()))));
        }
        bindPhoto(content);
        if (circle != null) {
            bindPhoto(circle);
        }
    }

    private void bindPhoto(View holder) {
        Avatars.bind(activity, holder.findViewById(R.id.avatar), holder.findViewById(R.id.avatarInitials),
                nameOf(AppData.get().getProfile()), ProfilePhotoStore.load(activity));
    }

    private static String nameOf(UserProfile profile) {
        return profile.getName() == null ? "" : profile.getName();
    }

    private static long firstWorkoutMillis() {
        long first = 0;
        for (Workout workout : AppData.get().finishedWorkouts()) {
            if (workout.getDateMillis() > 0 && (first == 0 || workout.getDateMillis() < first)) {
                first = workout.getDateMillis();
            }
        }
        return first;
    }

    private void drawShortcuts() {
        LinearLayout row = content.findViewById(R.id.accountShortcuts);
        row.removeAllViews();
        // With large text or on a narrow phone they stack, so names and values keep the full width.
        row.setOrientation(Rows.isCompact(activity) ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        List<?> records = AppData.get().strength().cached();
        addTile(row, R.drawable.ic_eq_barbell, R.string.gx_records, records == null || records.isEmpty() ? null
                : count(R.plurals.gx_records_count, records.size()),
                () -> activity.startActivity(RecordsActivity.intent(activity)));

        long today = LocalDate.now().toEpochDay();
        int recent = ProgressData.completed(AppData.get().getWorkouts(), today - ACTIVITY_DAYS + 1, today,
                ZoneId.systemDefault()).size();
        String history = AppData.get().finishedWorkouts().isEmpty() ? activity.getString(R.string.rd_no_workouts_yet)
                : activity.getString(R.string.gx_in_four_weeks, count(R.plurals.ux_completed_workouts, recent));
        addTile(row, R.drawable.ic_history, R.string.rd_workout_history, history, () -> {
            window.close();
            new ProgressFilters(activity).openHistory(null);
            activity.selectTab(R.id.nav_progress);
        });
    }

    private String count(int plural, int number) {
        return activity.getResources().getQuantityString(plural, number, number);
    }

    private void addTile(LinearLayout row, int icon, int title, String value, Runnable action) {
        View tile = activity.getLayoutInflater().inflate(R.layout.item_account_tile, row, false);
        ImageView image = tile.findViewById(R.id.tileIcon);
        image.setImageResource(icon);
        image.setColorFilter(activity.getColor(R.color.text_secondary));
        ((TextView) tile.findViewById(R.id.tileTitle)).setText(title);
        TextView valueView = tile.findViewById(R.id.tileValue);
        valueView.setVisibility(value == null ? View.GONE : View.VISIBLE);
        valueView.setText(value);
        tile.setContentDescription(activity.getString(title) + (value == null ? "" : ", " + value));
        tile.setOnClickListener(view -> action.run());
        boolean stacked = row.getOrientation() == LinearLayout.VERTICAL;
        LinearLayout.LayoutParams params = stacked ? new LinearLayout.LayoutParams(-1, -2)
                : new LinearLayout.LayoutParams(0, -1, 1);
        if (row.getChildCount() > 0) {
            int gap = PageUi.dp(activity, 12);
            params.topMargin = stacked ? gap : 0;
            params.setMarginStart(stacked ? 0 : gap);
        }
        row.addView(tile, params);
    }

    /** A titled run of open rows, separated by thin lines and no card around them. */
    private LinearLayout group(LinearLayout sections, int title) {
        Rows.section(sections, activity.getString(title));
        LinearLayout group = PageUi.column(activity);
        group.setDividerDrawable(AppCompatResources.getDrawable(activity, R.drawable.divider_row));
        group.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);
        sections.addView(group, new LinearLayout.LayoutParams(-1, -2));
        return group;
    }

    private void row(LinearLayout group, int title, String value, Runnable action) {
        Rows.add(group, 0, activity.getString(title), null, value, action);
    }

    private void drawTraining(LinearLayout sections, UserProfile profile) {
        LinearLayout group = group(sections, R.string.rd_training);
        row(group, R.string.ux_training_goal, PageUi.goal(activity, profile.getGoal()), () -> open("program"));
        int days = profile.getTrainingDays().size();
        row(group, R.string.rd_frequency, days == 0 ? activity.getString(R.string.rd_not_set)
                : count(R.plurals.rd_days_per_week, days), () -> open("program"));
    }

    private void drawPersonal(LinearLayout sections, UserProfile profile) {
        LinearLayout group = group(sections, R.string.account_you);
        row(group, R.string.ux_personal_details, null, () -> open("personal"));
        row(group, R.string.tab_group, profile.getGroupId() == null ? activity.getString(R.string.friends_none) : null,
                () -> open("group"));
        Rows.add(group, 0, activity.getString(R.string.data_title), activity.getString(R.string.data_row), null,
                () -> open(YourDataActivity.class));
    }

    private void drawPreferences(LinearLayout sections) {
        LinearLayout group = group(sections, R.string.ux_preferences);
        row(group, R.string.units_title, AppSettings.unitsInWords(), () -> AppSettings.units(activity, this::refresh));
        row(group, R.string.ux_language, AppSettings.languageName(activity), () -> AppSettings.language(activity));
        row(group, R.string.reminders_title, activity.getString(new Prefs(activity).isRemindersEnabled()
                ? R.string.rd_on : R.string.rd_off), () -> open(RemindersActivity.class));
        row(group, R.string.tips_title, TipsActivity.state(activity), () -> open(TipsActivity.class));
        Rows.add(group, 0, activity.getString(R.string.ux_connections), activity.getString(R.string.connections_row),
                null, () -> open("connections"));
        Rows.add(group, 0, activity.getString(R.string.coach_settings), activity.getString(R.string.coach_settings_row),
                null, () -> open(MyAiActivity.class));
        row(group, R.string.ux_about, null, () -> AboutDialog.show(activity));
    }

    private void open(String page) {
        activity.startActivity(Places.of(activity, page));
    }

    private void open(Class<?> screen) {
        activity.startActivity(new Intent(activity, screen));
    }

    private void askToSignOut() {
        int message = AccountData.workoutsWaiting() == 0 ? R.string.logout_message : R.string.logout_unsent;
        new MaterialAlertDialogBuilder(activity).setTitle(R.string.logout_title).setMessage(message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.logout, (dialog, which) -> activity.signOut()).show();
    }
}
