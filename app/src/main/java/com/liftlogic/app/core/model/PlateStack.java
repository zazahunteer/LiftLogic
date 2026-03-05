package com.liftlogic.app.core.model;

/**
 * One plate size of a gym and how many pairs of it exist.
 */
public class PlateStack {

    private double weight;
    private int pairs;

    /** Empty constructor, Firestore needs it to build the object. */
    public PlateStack() {
    }

    public PlateStack(double weight, int pairs) {
        this.weight = weight;
        this.pairs = pairs;
    }

    public double getWeight() {
        return weight;
    }

    public void setWeight(double weight) {
        this.weight = weight;
    }

    public int getPairs() {
        return pairs;
    }

    public void setPairs(int pairs) {
        this.pairs = pairs;
    }
}
