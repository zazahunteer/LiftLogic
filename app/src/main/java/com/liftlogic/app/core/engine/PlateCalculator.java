package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.PlateStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Finds which plates to put on each side of the bar.
 *
 * A gym has a limited number of each plate, so the simple way (always take the
 * biggest plate that fits) can fail. Example: 30 kg per side with one 25 and
 * three 10 plates. The simple way takes 25 and gets stuck, the right answer is
 * 10 + 10 + 10.
 *
 * The class uses dynamic programming: for every weight from 0 up to the target
 * it remembers the smallest number of plates that gives exactly this weight.
 */
public class PlateCalculator {

    /** Weights are counted in hundredths, so the table can use whole numbers. */
    private static final int PARTS = 100;

    private static final int MAX_PER_SIDE = 500;
    private static final int NOT_POSSIBLE = Integer.MAX_VALUE;

    /**
     * All weights are in one unit, kilograms or pounds.
     *
     * @param targetTotal the wanted weight of the loaded bar
     * @param barWeight   the weight of the empty bar
     * @param stacks      the plates of the gym
     * @return the plates per side for the target, or for the closest lighter weight
     */
    public PlateResult solve(double targetTotal, double barWeight, List<PlateStack> stacks) {
        int target = (int) Math.round((targetTotal - barWeight) / 2 * PARTS);
        if (target <= 0) {
            boolean barIsEnough = Math.abs(targetTotal - barWeight) < 0.001;
            return new PlateResult(new ArrayList<Double>(), barWeight, barIsEnough);
        }
        target = Math.min(target, MAX_PER_SIDE * PARTS);

        List<PlateStack> usable = fromLightToHeavy(stacks);
        int types = usable.size();

        // best[t][s]: the smallest number of plates that gives the weight s
        // using only the first t plate sizes. used[t][s]: how many plates of
        // size t are in that answer.
        int[][] best = new int[types + 1][target + 1];
        int[][] used = new int[types + 1][target + 1];
        for (int s = 1; s <= target; s++) {
            best[0][s] = NOT_POSSIBLE;
        }

        for (int t = 1; t <= types; t++) {
            int weight = (int) Math.round(usable.get(t - 1).getWeight() * PARTS);
            int pairs = usable.get(t - 1).getPairs();
            for (int s = 0; s <= target; s++) {
                best[t][s] = best[t - 1][s];
                for (int count = 1; count <= pairs && count * weight <= s; count++) {
                    int rest = best[t - 1][s - count * weight];
                    if (rest != NOT_POSSIBLE && rest + count <= best[t][s]) {
                        best[t][s] = rest + count;
                        used[t][s] = count;
                    }
                }
            }
        }

        // The weight 0 is always possible, so this loop always stops.
        int reached = target;
        while (best[types][reached] == NOT_POSSIBLE) {
            reached--;
        }

        // Walk back through the table to read which plates were used.
        List<Double> perSide = new ArrayList<>();
        int left = reached;
        for (int t = types; t >= 1; t--) {
            int count = used[t][left];
            for (int i = 0; i < count; i++) {
                perSide.add(usable.get(t - 1).getWeight());
            }
            left -= count * (int) Math.round(usable.get(t - 1).getWeight() * PARTS);
        }
        Collections.sort(perSide, Collections.reverseOrder());

        double total = barWeight + 2.0 * reached / PARTS;
        return new PlateResult(perSide, total, reached == target);
    }

    /**
     * The plates that exist. The heaviest size comes last and so decides: of two equally short
     * answers the one with the heavier plates wins, 45 + 25 + 5 and not 25 + 25 + 25.
     */
    private static List<PlateStack> fromLightToHeavy(List<PlateStack> stacks) {
        List<PlateStack> usable = new ArrayList<>();
        for (PlateStack stack : stacks) {
            if (stack.getPairs() > 0 && stack.getWeight() > 0) {
                usable.add(stack);
            }
        }
        Collections.sort(usable, Comparator.comparingDouble(PlateStack::getWeight));
        return usable;
    }
}
