package com.liftlogic.app.core.engine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads a spoken set like "80 kilos 8 reps", "8 at 80" or "82 and a half times 6".
 *
 * The words next to a number say what it is, and only without them the order decides:
 * first the weight, then the reps. A single number without a word means reps. English,
 * Russian and Hebrew are understood, with digits and with number words.
 */
public final class VoiceSetParser {

    public enum Unit { KILOGRAMS, POUNDS, NOT_SAID }

    /** What was understood from the speech. */
    public static final class Result {
        public final boolean hasWeight;
        /** In the unit that was said. */
        public final double weight;
        public final Unit unit;
        public final boolean hasReps;
        public final int reps;

        private Result(Number weight, Number reps) {
            this.hasWeight = weight != null;
            this.weight = weight == null ? 0 : weight.value;
            this.unit = weight == null || weight.unit == null ? Unit.NOT_SAID : weight.unit;
            this.hasReps = reps != null;
            this.reps = reps == null ? 0 : (int) reps.value;
        }
    }

    private enum Role { WEIGHT, REPS, SETS }

    /** One number of the sentence with everything the words around it say. */
    private static final class Number {
        private double value;
        private Role role;
        private Unit unit;
        /** The size of the last number word, or null after digits. */
        private SpokenNumbers.Size last;
        /** The word between the number before and this one, or null. */
        private String link;

        private Number(double value, SpokenNumbers.Size last) {
            this.value = value;
            this.last = last;
        }
    }

    private static final int MOST_REPS = 1000;
    /** More reps than this in one breath are most likely two numbers. */
    private static final int LIKELY_REPS = 50;

    private static final Pattern TOKEN = Pattern.compile("\\d+(?:\\.\\d+)?|\\p{L}+|[×*]");
    private static final Set<String> KILOGRAMS = words("kg kgs kilo kilos kilogram kilograms"
            + " кг кило килограмм килограмма килограммов קג קילו קילוגרם קילוגרמים");
    private static final Set<String> POUNDS = words("lb lbs pound pounds фунт фунта фунтов פאונד פאונדים ליברות");
    private static final Set<String> REPS = words("rep reps repetition repetitions"
            + " раз раза повтор повтора повторов повторение повторения повторений חזרה חזרות פעמים");
    private static final Set<String> SETS = words("set sets подход подхода подходов сет сета сетов סט סטים");
    /** "8 at 80": the reps come first. */
    private static final Set<String> REPS_FIRST = words("at with с при עם של");
    /** "8 по 80" and "80 по 8" are both said: the bigger number is the weight. */
    private static final Set<String> EITHER = words("по");
    private static final Set<String> POINT = words("point dot точка запятая целых נקודה");
    private static final Set<String> HALF = words("half половиной חצי וחצי");
    private static final Set<String> FILLER = words("and a an и с");

    private VoiceSetParser() {
    }

    private static Set<String> words(String text) {
        return new HashSet<>(Arrays.asList(text.split(" ")));
    }

    /** @return what was understood, or null when it can not be a set */
    public static Result parse(String spoken) {
        if (spoken == null) {
            return null;
        }
        List<Number> numbers = numbers(tokens(spoken));
        numbers.removeIf(number -> number.role == Role.SETS);
        splitUnlikelyReps(numbers);
        Number weight = first(numbers, Role.WEIGHT);
        Number reps = first(numbers, Role.REPS);
        List<Number> free = new ArrayList<>(numbers);
        free.removeIf(number -> number.role != null);
        if (weight == null && reps == null && free.size() == 1) {
            reps = free.get(0);
        } else if (weight == null && reps == null && free.size() > 1) {
            boolean swapped = weightIsSecond(free.get(0), free.get(1));
            weight = free.get(swapped ? 1 : 0);
            reps = free.get(swapped ? 0 : 1);
        } else if (weight == null && !free.isEmpty()) {
            weight = free.get(0);
        } else if (reps == null && !free.isEmpty()) {
            reps = free.get(0);
        }
        boolean possible = (weight != null || reps != null)
                && (reps == null || reps.value >= 1 && reps.value <= MOST_REPS && whole(reps.value));
        // Two weights and no reps: it is not clear which one is meant.
        boolean unclear = reps == null && numbers.size() > 1;
        return possible && !unclear ? new Result(weight, reps) : null;
    }

    private static boolean weightIsSecond(Number first, Number second) {
        if (second.link != null && REPS_FIRST.contains(second.link)) {
            return true;
        }
        if (second.link != null && EITHER.contains(second.link)) {
            return second.value > first.value;
        }
        return whole(first.value) && !whole(second.value);
    }

    private static boolean whole(double value) {
        return value == Math.rint(value);
    }

    private static Number first(List<Number> numbers, Role role) {
        for (Number number : numbers) {
            if (number.role == role) {
                return number;
            }
        }
        return null;
    }

    private static List<String> tokens(String spoken) {
        String text = spoken.toLowerCase(Locale.ROOT)
                .replaceAll("(?<=\\d),(?=\\d)", ".")
                .replaceAll("[\"'\u05f3\u05f4\u201c\u201d\u2019]", "");
        List<String> tokens = new ArrayList<>();
        Matcher matcher = TOKEN.matcher(text);
        while (matcher.find()) {
            tokens.add(matcher.group());
        }
        return tokens;
    }

    private static List<Number> numbers(List<String> tokens) {
        List<Number> numbers = new ArrayList<>();
        Number open = null; // the number that the next word may still belong to
        String link = null;
        for (int i = 0; i < tokens.size(); i++) {
            String token = tokens.get(i);
            Number read = read(token);
            if (read != null) {
                boolean fraction = open != null && whole(open.value) && isFraction(tokens, i, read);
                int joined = open == null || open.last == null || read.last == null ? -1
                        : SpokenNumbers.join((int) open.value, open.last, SpokenNumbers.of(token));
                if (fraction) {
                    open.value += read.value / (read.value < 10 ? 10 : 100);
                    open.last = null;
                } else if (joined >= 0) {
                    open.value = joined;
                    open.last = read.last;
                } else {
                    read.link = link;
                    numbers.add(read);
                    open = read;
                }
                link = null;
            } else if (open != null && HALF.contains(token)) {
                open.value += 0.5;
                open.last = null;
            } else if (POINT.contains(token) || open != null && FILLER.contains(token)
                    && i + 1 < tokens.size() && continues(tokens.get(i + 1))) {
                continue; // "one hundred and twenty", "82 point 5", "82 с половиной"
            } else {
                if (!numbers.isEmpty()) {
                    mark(numbers.get(numbers.size() - 1), token);
                }
                link = link == null && !isUnit(token) ? token : link;
                open = null;
            }
        }
        return numbers;
    }

    private static boolean continues(String token) {
        return HALF.contains(token) || SpokenNumbers.of(token) != null || FILLER.contains(token)
                || Character.isDigit(token.charAt(0));
    }

    /** The part after a point: "82 point 5", and in Russian also "82 и 5". */
    private static boolean isFraction(List<String> tokens, int index, Number read) {
        String before = tokens.get(index - 1);
        String after = index + 1 < tokens.size() ? tokens.get(index + 1) : "";
        return POINT.contains(before) && read.value < 100
                || "и".equals(before) && read.value == 5 && !REPS.contains(after);
    }

    private static Number read(String token) {
        if (Character.isDigit(token.charAt(0))) {
            return new Number(Double.parseDouble(token), null);
        }
        SpokenNumbers.Word word = SpokenNumbers.of(token);
        if (word == null) {
            return null;
        }
        return new Number(word.value, word.size);
    }

    private static boolean isUnit(String token) {
        return KILOGRAMS.contains(token) || POUNDS.contains(token) || REPS.contains(token) || SETS.contains(token);
    }

    private static void mark(Number number, String token) {
        if (number.role != null) {
            return;
        }
        if (KILOGRAMS.contains(token) || POUNDS.contains(token)) {
            number.role = Role.WEIGHT;
            number.unit = KILOGRAMS.contains(token) ? Unit.KILOGRAMS : Unit.POUNDS;
        } else if (REPS.contains(token)) {
            number.role = Role.REPS;
        } else if (SETS.contains(token)) {
            number.role = Role.SETS;
        }
    }

    /** "Eighty eight reps" is 80 by 8 said in one breath. */
    private static void splitUnlikelyReps(List<Number> numbers) {
        if (numbers.size() != 1 || numbers.get(0).role != Role.REPS || numbers.get(0).last == null
                || numbers.get(0).value <= LIKELY_REPS) {
            return;
        }
        Number both = numbers.get(0);
        int small = (int) both.value % 100 < 20 ? (int) both.value % 100 : (int) both.value % 10;
        if (small > 0 && small < both.value) {
            Number weight = new Number(both.value - small, null);
            weight.role = Role.WEIGHT;
            both.value = small;
            numbers.add(0, weight);
        }
    }
}
