package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Made-up people who bench for some weeks and do what the app asks, as far as their real strength allows.
 * It shows whether the asked weights fit a person. It does not show that a person gets stronger: the growth
 * is given from outside, and the people follow the same rep curve the formulas were made from.
 */
final class PeopleSimulation {

    /** Decides one line of the plan for one day. */
    interface Coach {
        /** @param hoursShort how much shorter than usual the night was, as the watch says */
        Prescription next(List<Workout> history, PlannedExercise line, Gym gym, long day, double hoursShort);
    }

    /** What happened to all the people together. */
    static final class Result {
        int sets;
        int failed;
        /** Whole reps that were really left, summed over all sets. A set that failed had none. */
        double reserve;
        int workouts;
        int deloads;
        /** The heaviest target of the first and of the last week, the average of all people. */
        double firstTop;
        double lastTop;

        double failedShare() {
            return failed / (double) sets;
        }

        double averageReserve() {
            return reserve / sets;
        }

        @Override
        public String toString() {
            return String.format(Locale.US, "failed %.1f%%, reps left %.2f", failedShare() * 100, averageReserve());
        }
    }

    static final Exercise BENCH = ExerciseCatalog.byId("bench_press");
    static final long FIRST_DAY = 20_454; // a Monday
    private static final double SET_FATIGUE = 0.0075;
    private static final double DAY_FORM = 0.02;
    private static final double SLEEP_PER_HOUR = 0.007;
    private static final double STATED_TOO_LOW = 0.95;

    /** One person with a strength nobody in the app knows. */
    private static final class Person {
        final Random random;
        final double startMax;
        final double k;

        Person(int seed) {
            random = new Random(seed);
            startMax = 90 + random.nextDouble() * 70;
            k = Math.max(18, 30 + random.nextGaussian() * 5);
        }

        double maxOn(long day, double weeklyGrowth) {
            return startMax * Math.pow(1 + weeklyGrowth, (day - FIRST_DAY) / 7.0);
        }

        /** Reps up to failure, with the part of the rep that was not finished. */
        double reps(double max, double kg) {
            return 1 + k * (max / kg - 1);
        }

        /** The answer to "how many more could you do": most people say less than they really had. */
        int stated(double left) {
            double said = left < 0.5 ? left : left - STATED_TOO_LOW;
            return (int) Math.max(0, Math.min(4, Math.round(said + random.nextGaussian() * (0.5 + 0.2 * left))));
        }
    }

    private final Coach coach;
    private final Gym gym;
    private final List<PlannedExercise> week;
    private final int[] weekDays;
    /** False for people who never answer the question about the reps left. */
    boolean answers = true;
    int people = 400;
    int weeks = 24;

    /** @param week the bench lines of one week, the first one is done on {@code weekDays[0]} */
    PeopleSimulation(Coach coach, Gym gym, List<PlannedExercise> week, int... weekDays) {
        this.coach = coach;
        this.gym = gym;
        this.week = week;
        this.weekDays = weekDays;
    }

    Result run(double weeklyGrowth) {
        Result result = new Result();
        for (int seed = 0; seed < people; seed++) {
            train(new Person(seed), weeklyGrowth, result);
        }
        return result;
    }

    private void train(Person person, double growth, Result result) {
        List<Workout> history = new ArrayList<>();
        // The week before: five reps with two left, the way most people find their weight.
        double known = BENCH.roundDown(person.startMax / (1 + 6 / person.k), gym);
        history.add(workout(FIRST_DAY - 4, null));
        for (int i = 0; i < 3; i++) {
            history.get(0).getSets().add(set(known, 5, 2, history.get(0), i));
        }
        double top = 0;
        for (int w = 0; w < weeks; w++) {
            top = 0;
            for (int d = 0; d < week.size(); d++) {
                long day = FIRST_DAY + w * 7L + weekDays[d];
                double hoursShort = person.random.nextInt(4) == 0 ? 1 + person.random.nextDouble() * 3 : 0;
                double today = person.maxOn(day, growth) * (1 + person.random.nextGaussian() * DAY_FORM)
                        * (1 - SLEEP_PER_HOUR * hoursShort);
                Prescription target = coach.next(history, week.get(d), gym, day, hoursShort);
                history.add(doWorkout(person, today, day, target, result));
                result.workouts++;
                result.deloads += target.getReason() == Prescription.Reason.DELOAD ? 1 : 0;
                top = Math.max(top, target.getWeight());
            }
            result.firstTop += w == 0 ? top / people : 0;
        }
        result.lastTop += top / people;
    }

    private Workout doWorkout(Person person, double today, long day, Prescription target, Result result) {
        Workout workout = workout(day, target);
        for (int i = 0; i < target.getSets(); i++) {
            double possible = person.reps(today * (1 - SET_FATIGUE * i), target.getWeight());
            int asked = target.getReps();
            if (i == 0 && target.getReason() == Prescription.Reason.OPEN_SET) {
                asked = Math.max(asked, (int) Math.floor(possible) - 1); // as many as possible with one left
            }
            int done = (int) Math.max(0, Math.min(asked, Math.floor(possible)));
            result.sets++;
            if (done < target.getReps()) {
                result.failed++;
            } else {
                result.reserve += Math.floor(possible) - done;
            }
            if (done > 0) {
                workout.getSets().add(set(target.getWeight(), done, person.stated(possible - done), workout, i));
            }
        }
        return workout;
    }

    private static Workout workout(long day, Prescription target) {
        Workout workout = new Workout();
        workout.setId("w" + day);
        workout.setEpochDay(day);
        workout.setDateMillis(day * 86_400_000L);
        workout.setFinished(true);
        if (target != null) {
            SessionTargets.freeze(workout, target, 180);
            SessionTargets.remember(workout, target);
        }
        return workout;
    }

    private SetEntry set(double kg, int reps, int left, Workout workout, int number) {
        SetEntry set = new SetEntry(BENCH.getId(), kg, reps, answers ? left : 0, workout.getDateMillis() + number);
        set.setEffortRecorded(answers);
        return set;
    }
}
