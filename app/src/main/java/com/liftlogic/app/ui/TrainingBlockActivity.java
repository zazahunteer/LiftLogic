package com.liftlogic.app.ui;

import android.content.Context;
import android.widget.LinearLayout;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.TrainingBlock;
import com.liftlogic.app.core.engine.Week;
import com.liftlogic.app.core.model.BlockPlan;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.data.AppData;

import java.time.LocalDate;

/** Training in blocks: how long a block is, where the user is in it, and when the easy week comes. */
public final class TrainingBlockActivity extends ProfilePage {

    /** "Week 3 of 6", "Easy week", or null without blocks. */
    static String now(Context context, UserProfile profile) {
        TrainingBlock block = TrainingBlock.of(profile, LocalDate.now().toEpochDay());
        return block == null ? null : block.isEasyWeek() ? context.getString(R.string.block_easy_now)
                : context.getString(R.string.block_week_of, block.week, block.weeks);
    }

    @Override
    int title() {
        return R.string.block_title;
    }

    @Override
    void draw(LinearLayout content) {
        UserProfile profile = AppData.get().getProfile();
        content.addView(PageUi.text(this, getString(R.string.block_what), R.style.Text_Secondary));
        if (profile.planLocked()) {
            content.addView(PageUi.text(this, getString(R.string.block_locked), R.style.Text_Secondary));
            return;
        }
        TrainingBlock block = TrainingBlock.of(profile, LocalDate.now().toEpochDay());
        LinearLayout length = Rows.nextGroup(content);
        Rows.add(length, 0, getString(R.string.block_length), null, block == null ? getString(R.string.block_off)
                : Formats.count(this, R.plurals.block_weeks, block.weeks), () -> chooseLength(profile, block));
        if (block == null) {
            return;
        }
        addWeeks(content, block);
        if (block.week > 1) {
            content.addView(PageUi.action(this, getString(R.string.block_start_new), false,
                    () -> set(profile, new BlockPlan(block.weeks, thisWeek()))));
        }
        if (!block.isEasyWeek()) {
            content.addView(PageUi.action(this, getString(R.string.block_easy_this_week), false,
                    () -> set(profile, TrainingBlock.endingWith(thisWeek(), block.weeks, profile))));
        }
    }

    private void addWeeks(LinearLayout content, TrainingBlock block) {
        LinearLayout weeks = Rows.nextGroup(content);
        for (int number = 1; number <= block.weeks; number++) {
            String name = getString(R.string.block_week, number);
            if (block.isEasy(number)) {
                name += " · " + getString(R.string.block_easy);
            }
            Rows.add(weeks, 0, name, ProgressText.range(block.firstDayOf(number), block.lastDayOf(number)),
                    number == block.week ? getString(R.string.block_now) : null, null);
        }
    }

    private static long thisWeek() {
        return Week.start(LocalDate.now(), AppLanguage.firstDay()).toEpochDay();
    }

    private void set(UserProfile profile, BlockPlan plan) {
        profile.setBlock(plan);
        AppData.get().saveProfile();
        redraw();
    }

    private void chooseLength(UserProfile profile, TrainingBlock block) {
        int choices = TrainingBlock.MAX_WEEKS - TrainingBlock.MIN_WEEKS + 2;
        String[] names = new String[choices];
        String[] details = new String[choices];
        names[0] = getString(R.string.block_off);
        details[0] = getString(R.string.block_off_detail);
        for (int i = 1; i < choices; i++) {
            int weeks = TrainingBlock.MIN_WEEKS + i - 1;
            names[i] = Formats.count(this, R.plurals.block_weeks, weeks);
            details[i] = Formats.count(this, R.plurals.block_weeks_detail, weeks - 1)
                    + (weeks == TrainingBlock.suggestedWeeks(profile) ? " " + getString(R.string.block_suggested) : "");
        }
        int current = block == null ? 0 : block.weeks - TrainingBlock.MIN_WEEKS + 1;
        ChoiceSheet.show(this, getString(R.string.block_length), null, names, details, current, 0, chosen -> {
            // The first weeks of the block stay as they were when only its length changes.
            set(profile, chosen == 0 ? null : new BlockPlan(TrainingBlock.MIN_WEEKS + chosen - 1,
                    block == null ? thisWeek() : block.from));
        });
    }
}
