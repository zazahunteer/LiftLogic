package com.liftlogic.app.core.model;

import java.util.ArrayList;
import java.util.List;

/**
 * A place where the user trains and the equipment it has.
 * Saved in Firestore at users/{uid}/gyms/{id}.
 */
public class Gym {
    /** The plate sizes the gym editor offers, in kilograms. */
    public static final double[] STANDARD_PLATES = {25, 20, 15, 10, 5, 2.5, 1.25};

    private String id;
    private String name;
    /** Names of {@link Equipment} values. */
    private List<String> equipment = new ArrayList<>();
    private double barWeight = 20;
    private double dumbbellStep = 2.5;
    private double machineStep = 5;
    private List<PlateStack> plates = new ArrayList<>();

    /** Empty constructor, Firestore needs it to build the object. */
    public Gym() {
    }

    /** A new gym with a usual set of plates and no equipment selected yet. */
    public static Gym createDefault(String name) {
        Gym gym = new Gym();
        gym.name = name;
        int[] pairs = {0, 2, 1, 2, 2, 2, 1};
        for (int i = 0; i < STANDARD_PLATES.length; i++) {
            gym.plates.add(new PlateStack(STANDARD_PLATES[i], pairs[i]));
        }
        return gym;
    }

    /** Id of the convention object, never a saved gym document. */
    public static final String CONVENTION_ID = "standard-convention";
    /** Pairs per plate size in the convention: enough that no realistic load runs out. */
    private static final int CONVENTION_PAIRS = 20;
    private static final double CONVENTION_BAR = 20;
    private static final double CONVENTION_DUMBBELL_STEP = 2.5;
    private static final double CONVENTION_MACHINE_STEP = 5;
    /** The same for a gym with pound plates. Weights are always stored in kilograms. */
    private static final double[] POUND_PLATES = {45, 35, 25, 10, 5, 2.5};
    private static final double POUND_BAR = 45;
    private static final double POUND_DUMBBELL_STEP = 5;
    private static final double POUND_MACHINE_STEP = 10;
    private static final double SAME_WEIGHT = 0.01;

    /**
     * The equipment convention used since the gym inventory editor was retired.
     *
     * Nothing is assumed missing: every equipment type is allowed, so no exercise is swapped
     * out silently because of an old inventory the user can no longer see. Load suggestions
     * round with documented steps: a saved gym's own bar and steps when the user once entered
     * them (their data, kept readable), otherwise a 20 kg bar, standard plates down to
     * 1.25 kg, 2.5 kg dumbbell steps and 5 kg machine steps. Someone who trains in pounds gets
     * a 45 lb bar, pound plates down to 2.5 lb, 5 lb dumbbell steps and 10 lb machine steps, or
     * no target could be loaded. These only shape suggestions; a load the user types is saved
     * exactly and is never capped or rounded by them.
     *
     * @param legacy the user's saved gym, or null
     * @param pounds true when the user trains in pounds
     */
    public static Gym conventional(Gym legacy, boolean pounds) {
        Gym gym = new Gym();
        gym.id = legacy != null && legacy.id != null ? legacy.id : CONVENTION_ID;
        gym.name = legacy != null ? legacy.name : null;
        for (Equipment item : Equipment.values()) {
            gym.equipment.add(item.name());
        }
        gym.barWeight = own(legacy == null ? 0 : legacy.barWeight, CONVENTION_BAR, POUND_BAR, pounds);
        gym.dumbbellStep = own(legacy == null ? 0 : legacy.dumbbellStep, CONVENTION_DUMBBELL_STEP,
                POUND_DUMBBELL_STEP, pounds);
        gym.machineStep = own(legacy == null ? 0 : legacy.machineStep, CONVENTION_MACHINE_STEP,
                POUND_MACHINE_STEP, pounds);
        for (double plate : pounds ? POUND_PLATES : STANDARD_PLATES) {
            gym.plates.add(new PlateStack(pounds ? Pounds.toKilograms(plate) : plate, CONVENTION_PAIRS));
        }
        return gym;
    }

    /** The value the user entered. A usual value of either unit is not an own one and follows the unit. */
    private static double own(double saved, double usual, double usualPounds, boolean pounds) {
        double inKilograms = Pounds.toKilograms(usualPounds);
        boolean entered = saved > 0 && Math.abs(saved - usual) > SAME_WEIGHT
                && Math.abs(saved - inKilograms) > SAME_WEIGHT;
        return entered ? saved : pounds ? inKilograms : usual;
    }

    /** True when the gym has this equipment. Exercises without equipment are always possible. */
    public boolean has(Equipment item) {
        return item == Equipment.BODYWEIGHT || equipment.contains(item.name());
    }

    /** The lightest plate that exists in the gym, or 0 when there are no plates. */
    public double smallestPlate() {
        double smallest = 0;
        for (PlateStack stack : plates) {
            if (stack.getPairs() > 0 && (smallest == 0 || stack.getWeight() < smallest)) {
                smallest = stack.getWeight();
            }
        }
        return smallest;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public List<String> getEquipment() {
        return equipment;
    }

    public void setEquipment(List<String> equipment) {
        this.equipment = equipment == null ? new ArrayList<String>() : equipment;
    }

    public double getBarWeight() {
        return barWeight;
    }

    public void setBarWeight(double barWeight) {
        this.barWeight = barWeight;
    }

    public double getDumbbellStep() {
        return dumbbellStep;
    }

    public void setDumbbellStep(double dumbbellStep) {
        this.dumbbellStep = dumbbellStep;
    }

    public double getMachineStep() {
        return machineStep;
    }

    public void setMachineStep(double machineStep) {
        this.machineStep = machineStep;
    }

    public List<PlateStack> getPlates() {
        return plates;
    }

    public void setPlates(List<PlateStack> plates) {
        this.plates = plates == null ? new ArrayList<PlateStack>() : plates;
    }
}
