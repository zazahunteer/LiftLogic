package com.liftlogic.app.ui;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.liftlogic.app.R;
import com.liftlogic.app.data.GroupMember;
import com.liftlogic.app.data.GroupTable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The table of a group: members ordered by how much of their own plan they did this week.
 * The row of the signed-in user is tinted, so it is found at a glance.
 */
public class LeaderboardAdapter extends RecyclerView.Adapter<LeaderboardAdapter.RowHolder> {

    static class RowHolder extends RecyclerView.ViewHolder {
        final View root;
        final TextView rank;
        final TextView initials;
        final TextView name;
        final TextView sets;
        final TextView percent;
        final View divider;

        RowHolder(View view) {
            super(view);
            root = view.findViewById(R.id.rowRoot);
            rank = view.findViewById(R.id.rank);
            initials = view.findViewById(R.id.initials);
            name = view.findViewById(R.id.name);
            sets = view.findViewById(R.id.sets);
            percent = view.findViewById(R.id.percent);
            divider = view.findViewById(R.id.rowDivider);
        }
    }

    private final List<GroupTable.Line> lines = new ArrayList<>();
    private final String myUid;

    public LeaderboardAdapter(String myUid) {
        this.myUid = myUid;
    }

    public void setMembers(List<GroupMember> members, long currentWeekStart) {
        lines.clear();
        lines.addAll(GroupTable.of(members, currentWeekStart));
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public RowHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new RowHolder(LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_leaderboard, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RowHolder holder, int position) {
        Context context = holder.itemView.getContext();
        GroupTable.Line line = lines.get(position);
        GroupMember member = line.member;
        boolean isMe = member.getUid() != null && member.getUid().equals(myUid);
        boolean first = line.place() == 1 && line.percent > 0;
        String memberName = member.getName() == null ? "" : member.getName();
        String none = context.getString(R.string.no_value);

        holder.rank.setText(line.hasPlan ? String.valueOf(line.place()) : none);
        holder.rank.setBackgroundResource(first ? R.drawable.bg_badge_accent : R.drawable.bg_rank);
        holder.rank.setTextColor(context.getColor(first ? R.color.volt : R.color.text_secondary));
        holder.initials.setText(initialsOf(memberName));
        holder.name.setText(isMe ? context.getString(R.string.group_you, memberName) : memberName);
        String sets = context.getResources().getQuantityString(R.plurals.planned_sets, line.sets, line.sets);
        int planned = member.getPlannedWorkouts();
        holder.sets.setText(!line.hasPlan ? context.getString(R.string.group_no_plan, sets)
                : context.getResources().getQuantityString(R.plurals.group_plan_done, planned, line.done, planned, sets));
        holder.percent.setText(line.hasPlan ? context.getString(R.string.percent_value, line.percent) : none);
        holder.root.setBackgroundColor(context.getColor(isMe ? R.color.volt_soft : R.color.transparent));
        holder.divider.setVisibility(position == lines.size() - 1 ? View.GONE : View.VISIBLE);
    }

    /** "Dana Levi" becomes "DL", "felix" becomes "F". */
    static String initialsOf(String name) {
        StringBuilder result = new StringBuilder();
        for (String word : name.trim().split("\\s+")) {
            if (!word.isEmpty() && result.length() < 2) {
                result.append(Character.toUpperCase(word.charAt(0)));
            }
        }
        return result.toString().toUpperCase(Locale.US);
    }

    @Override
    public int getItemCount() {
        return lines.size();
    }
}
