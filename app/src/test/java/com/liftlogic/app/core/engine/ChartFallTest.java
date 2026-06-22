package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;

import java.time.LocalDate;

/** The line under a chart: a clear fall at the end is said before the way since the start. */
public class ChartFallTest {
    private static final Exercise BENCH = ExerciseCatalog.byId("bench_press");
    private static final long MONDAY = LocalDate.of(2026, 12, 21).toEpochDay();
}
