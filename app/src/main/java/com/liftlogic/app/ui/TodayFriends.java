package com.liftlogic.app.ui;

import android.view.View;
import android.widget.LinearLayout;

import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.Week;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.DataCallback;
import com.liftlogic.app.data.GroupMember;
import com.liftlogic.app.data.GroupTable;

import java.time.LocalDate;
import java.util.List;

/** One quiet line on Today for people who train with friends: the own place in the table of this week. */
final class TodayFriends {
    private final Fragment today;
    private final LinearLayout holder;
    private Runnable stop;
    private String shownGroup;

    TodayFriends(Fragment today, LinearLayout holder) {
        this.today = today;
        this.holder = holder;
    }

    /** Listens only while Today is on the screen. */
    void start() {
        String groupId = AppData.get().getProfile().getGroupId();
        if (groupId == null) {
            holder.removeAllViews();
            holder.setVisibility(View.GONE);
            return;
        }
        if (!groupId.equals(shownGroup)) {
            show(null);
            shownGroup = groupId;
        }
        if (stop != null) {
            return;
        }
        stop = AppData.get().groups().listenMembers(groupId, new DataCallback<List<GroupMember>>() {
            @Override
            public void onSuccess(List<GroupMember> members) {
                show(place(members));
            }

            @Override
            public void onError(Exception error) {
                // The row still opens Friends, and that screen says what is wrong.
                show(null);
            }
        });
    }

    void stop() {
        if (stop != null) {
            stop.run();
            stop = null;
        }
    }

    private void show(@Nullable String place) {
        if (!today.isAdded()) {
            return;
        }
        holder.removeAllViews();
        holder.setVisibility(View.VISIBLE);
        Rows.add(Rows.group(holder), R.drawable.ic_group, today.getString(R.string.tab_group), place, null,
                () -> today.startActivity(Places.of(today.requireContext(), "group")));
    }

    /** "2nd of 5 this week" in numbers, or null when there is nothing to compare yet. */
    @Nullable
    private String place(List<GroupMember> members) {
        String uid = AppData.get().auth().uid();
        for (GroupTable.Line line : GroupTable.of(members, Week.groupStart(LocalDate.now()))) {
            if (uid != null && uid.equals(line.member.getUid()) && line.place() > 0 && members.size() > 1) {
                return today.getString(R.string.friends_place, line.place(), members.size());
            }
        }
        return null;
    }
}
