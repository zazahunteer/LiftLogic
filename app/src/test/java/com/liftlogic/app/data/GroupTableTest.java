package com.liftlogic.app.data;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

public class GroupTableTest {
    private static final long WEEK = 20808;

    private static GroupMember row(String name, long week, double volume, int planned, int done, int percent) {
        GroupMember row = new GroupMember(name, name, week, 10, volume, 1);
        row.setPlannedWorkouts(planned);
        row.setDoneWorkouts(done);
        row.setPlanPercent(percent);
        return row;
    }

    @Test
    public void theOwnPlanDecidesAndNotTheWeight() {
        List<GroupTable.Line> table = GroupTable.of(Arrays.asList(
                row("Heavy", WEEK, 40000, 4, 2, 50), row("Beginner", WEEK, 3000, 2, 2, 100)), WEEK);
        assertEquals("Beginner", table.get(0).member.getName());
        assertEquals(1, table.get(0).place());
        assertEquals(2, table.get(1).place());
    }

    @Test
    public void equalResultsShareAPlace() {
        List<GroupTable.Line> table = GroupTable.of(Arrays.asList(row("Zoe", WEEK, 1, 3, 3, 100),
                row("Adam", WEEK, 1, 5, 5, 100), row("Mia", WEEK, 1, 5, 4, 80)), WEEK);
        assertEquals("Adam", table.get(0).member.getName());
        assertEquals(1, table.get(0).place());
        assertEquals(1, table.get(1).place());
        assertEquals(3, table.get(2).place());
    }

    @Test
    public void lastWeekDoesNotCountButThePlanIsKnown() {
        GroupTable.Line line = GroupTable.of(Arrays.asList(row("Mia", WEEK - 7, 1, 5, 4, 80)), WEEK).get(0);
        assertEquals(0, line.percent);
        assertEquals(0, line.done);
        assertEquals(0, line.sets);
        assertEquals(5, line.member.getPlannedWorkouts());
    }

    /** Rows of older versions have no numbers of the plan. They stay in the table, without a place. */
    @Test
    public void anOldRowStaysAtTheEndWithoutAPlace() {
        List<GroupTable.Line> table = GroupTable.of(Arrays.asList(
                new GroupMember("old", null, WEEK, 30, 90000, 1), row("Mia", WEEK, 1, 5, 0, 0)), WEEK);
        assertEquals("Mia", table.get(0).member.getName());
        assertFalse(table.get(1).hasPlan);
        assertEquals(0, table.get(1).place());
        assertEquals(30, table.get(1).sets);
    }
}
