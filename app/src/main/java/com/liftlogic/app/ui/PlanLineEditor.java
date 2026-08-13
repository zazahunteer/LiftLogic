package com.liftlogic.app.ui;

import java.util.ArrayList;
import java.util.List;

/** The numbers of one exercise of a plan day: minus and plus in place, the rare ones behind "More". */
final class PlanLineEditor {
    private static final int MAX_SETS = 100;
    private static final int MAX_REPS = 1000;
    private static final int MAX_WEIGHT = 5000;
    private static final int MAX_RIR = 5;
    static final int MAX_REST = 3600;

    private final List<StepRow> rows = new ArrayList<>();

    private void changed() {
        for (StepRow row : rows) {
            row.refresh();
        }
    }

    private void setRange(int low, int high) {
        changed();
    }

    private static int limit(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
