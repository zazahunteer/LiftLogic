package com.liftlogic.app.data;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** The table of a group for one week: whoever did more of the own plan stands higher. */
public final class GroupTable {

    /** One line of the table. */
    public static final class Line {
        public final GroupMember member;
        /** False for a member without a plan, or with an older version of the app that does not send it. */
        public final boolean hasPlan;
        /** Workouts, sets and percent of this week. Numbers of an older week count as zero. */
        public final int done;
        public final int sets;
        public final int percent;
        /** Equal results share a place. 0 when there is nothing to compare. */
        private int place;

        private Line(GroupMember member, long weekStart) {
            this.member = member;
            boolean current = member.getWeekStart() == weekStart;
            hasPlan = member.getPlannedWorkouts() > 0;
            done = current ? member.getDoneWorkouts() : 0;
            sets = current ? member.getWeeklySets() : 0;
            percent = current ? member.getPlanPercent() : 0;
        }

        public int place() {
            return place;
        }

        private String name() {
            return member.getName() == null ? "" : member.getName();
        }
    }

    private GroupTable() {
    }

    /** @param weekStart the Monday of the current week, as days since 1970-01-01 */
    public static List<Line> of(List<GroupMember> members, long weekStart) {
        List<Line> lines = new ArrayList<>();
        for (GroupMember member : members) {
            lines.add(new Line(member, weekStart));
        }
        lines.sort(Comparator.comparing((Line line) -> !line.hasPlan)
                .thenComparing(line -> -line.percent)
                .thenComparing(Line::name, String.CASE_INSENSITIVE_ORDER));
        for (int i = 0; i < lines.size(); i++) {
            Line line = lines.get(i);
            Line before = i == 0 ? null : lines.get(i - 1);
            if (line.hasPlan) {
                line.place = before != null && before.percent == line.percent ? before.place : i + 1;
            }
        }
        return lines;
    }
}
