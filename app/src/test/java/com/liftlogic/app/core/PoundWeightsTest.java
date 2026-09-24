package com.liftlogic.app.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.engine.PlateCalculator;
import com.liftlogic.app.core.engine.PlateResult;
import com.liftlogic.app.core.engine.ProgressionEngine;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.PlateStack;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Someone who trains in pounds has a 45 lb bar and pound plates, so the targets must fit them. */
public class PoundWeightsTest {
    private static final double KG_PER_POUND = 0.45359237;
    private static final int BENCH_TOP = ExerciseCatalog.byId("bench_press").getMaxReps();
    private final Gym pounds = Gym.conventional(null, true);

    private static double inPounds(double kilograms) {
        return kilograms / KG_PER_POUND;
    }

    private static Workout session(String id, double weightInPounds, int reps) {
        Workout workout = new Workout();
        workout.setId("one");
        for (int i = 0; i < 3; i++) {
            workout.getSets().add(new SetEntry(id, weightInPounds * KG_PER_POUND, reps, 2, 1));
        }
        return workout;
    }

    @Test
    public void theBenchGoesUpByFivePounds() {
        Prescription next = new ProgressionEngine().prescribe(ExerciseCatalog.byId("bench_press"),
                Collections.singletonList(session("bench_press", 135, BENCH_TOP)), pounds, 3, null);
        assertEquals(Prescription.Reason.INCREASE_WEIGHT, next.getReason());
        assertEquals(140, inPounds(next.getWeight()), 1e-6);
    }

    @Test
    public void everyBarbellTargetCanBeLoaded() {
        Random random = new Random(7);
        for (int i = 0; i < 2000; i++) {
            double weight = 45 + 5 * random.nextInt(90);
            Prescription next = new ProgressionEngine().prescribe(ExerciseCatalog.byId("squat"),
                    Collections.singletonList(session("squat", weight, 1 + random.nextInt(20))), pounds, 3,
                    null);
            double steps = (inPounds(next.getWeight()) - 45) / 5;
            assertEquals(weight + " lb gave " + inPounds(next.getWeight()), Math.rint(steps), steps, 1e-6);
        }
    }

    @Test
    public void dumbbellsAndMachinesHaveTheirOwnSteps() {
        assertEquals(5, inPounds(ExerciseCatalog.byId("db_bench_press").weightStep(pounds)), 1e-6);
        assertEquals(10, inPounds(ExerciseCatalog.byId("leg_press").weightStep(pounds)), 1e-6);
    }

    /** The equipment saved in a running workout follows the units when they are changed, own steps stay. */
    @Test
    public void changingTheUnitsChangesOnlyTheUsualValues() {
        Gym usual = Gym.conventional(null, false);
        assertEquals(20, usual.getBarWeight(), 0);
        assertEquals(45, inPounds(Gym.conventional(usual, true).getBarWeight()), 1e-6);
        assertEquals(20, Gym.conventional(pounds, false).getBarWeight(), 0);
        assertEquals(2.5, Gym.conventional(pounds, false).getDumbbellStep(), 0);

        Gym own = new Gym();
        own.setBarWeight(15);
        own.setDumbbellStep(1);
        own.setMachineStep(7);
        for (boolean inPounds : new boolean[]{false, true}) {
            Gym kept = Gym.conventional(own, inPounds);
            assertEquals(15, kept.getBarWeight(), 0);
            assertEquals(1, kept.getDumbbellStep(), 0);
            assertEquals(7, kept.getMachineStep(), 0);
        }
    }

    @Test
    public void platesOfAPoundBar() {
        List<PlateStack> stacks = new ArrayList<>();
        for (PlateStack stack : pounds.getPlates()) {
            stacks.add(new PlateStack(inPounds(stack.getWeight()), stack.getPairs()));
        }
        PlateResult plates = new PlateCalculator().solve(225, 45, stacks);
        assertTrue(plates.isExact());
        assertEquals(2, plates.getPlatesPerSide().size());
        assertEquals(45, plates.getPlatesPerSide().get(0), 1e-6);
        assertEquals(Arrays.asList(45L, 45L, 10L), rounded(new PlateCalculator().solve(245, 45, stacks)));
        assertTrue("a very strong lifter", new PlateCalculator().solve(765, 45, stacks).isExact());
    }

    /** 25 + 25 + 25 is as many plates, but nobody loads a bar like that. */
    @Test
    public void theHeaviestPlateGoesOnFirst() {
        List<PlateStack> stacks = new ArrayList<>();
        for (double plate : new double[]{45, 35, 25, 10, 5, 2.5}) {
            stacks.add(new PlateStack(plate, 20));
        }
        assertEquals(Arrays.asList(45L, 25L, 5L), rounded(new PlateCalculator().solve(195, 45, stacks)));
        List<PlateStack> kilograms = Gym.conventional(null, false).getPlates();
        assertEquals(Arrays.asList(25L, 5L), rounded(new PlateCalculator().solve(80, 20, kilograms)));
    }

    private static List<Long> rounded(PlateResult plates) {
        List<Long> whole = new ArrayList<>();
        for (double plate : plates.getPlatesPerSide()) {
            whole.add(Math.round(plate));
        }
        return whole;
    }
}
