package com.liftlogic.app.core.engine;

import java.util.Collections;
import java.util.List;

/**
 * The answer of {@link PlateCalculator}.
 */
public class PlateResult {

    private final List<Double> platesPerSide;
    private final double totalWeight;
    private final boolean exact;

    public PlateResult(List<Double> platesPerSide, double totalWeight, boolean exact) {
        this.platesPerSide = Collections.unmodifiableList(platesPerSide);
        this.totalWeight = totalWeight;
        this.exact = exact;
    }

    /** The plates to put on each side of the bar, heaviest first. */
    public List<Double> getPlatesPerSide() {
        return platesPerSide;
    }

    /** The weight of the loaded bar. */
    public double getTotalWeight() {
        return totalWeight;
    }

    /** False when the wanted weight is not possible and the closest lighter one is shown. */
    public boolean isExact() {
        return exact;
    }
}
