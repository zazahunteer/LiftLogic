package com.liftlogic.app.data.ai;

import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Finds out with plain code what a question is about, so only the data that
 * matters is sent: a bench press question gets the bench press history, a
 * food question the food summary. No AI call is spent on this.
 */
public final class QuestionTopics {
    public final boolean nutrition;
    public final boolean recovery;
    public final boolean program;
    /** Body weight or tape measurements. */
    public final boolean body;
    /** A question about the app itself ("where is the button ..."): it needs no personal data. */
    public final boolean appHelp;
    /** At most {@link #MAX_EXERCISES} exercise ids, best match first. */
    public final List<String> exerciseIds;
    /** The user asked for a long or detailed answer. */
    public final boolean detailed;

    static final int MAX_EXERCISES = 2;

    private static final List<String> NUTRITION_WORDS = Arrays.asList(
            "food", " eat", " ate ", "diet", "calorie", "kcal", "protein", "carb", "fat ", "fats", "meal",
            "nutrition", "macro", "bulk", "cut ", "cutting", "weight loss", "lose weight", "gain weight", "hungry",
            "snack", "breakfast", "lunch", "dinner", "supplement", "creatine",
            "אוכל", "תזונה", "חלבון", "קלוריות", "פחמימות", "שומן", "דיאטה", "ארוחה");
    private static final List<String> RECOVERY_WORDS = Arrays.asList(
            "sleep", "slept", "tired", "fatigue", "recover", "readiness", "hrv", "pulse", "heart rate", "sore",
            "pain", "hurt", "injur", "sick", " ill ", " ill,", "energy", "stress", "rest day", "deload", "exhausted", "watch",
            "שינה", "עייף", "התאוששות", "כאב", "חולה", "אנרגיה", "סטרס", "מוכנות");
    private static final List<String> PROGRAM_WORDS = Arrays.asList(
            "program", "plan", "split", "routine", "volume", "sets", "schedule", "workout", "session", "today",
            "tomorrow", "next", "week", "progress", "plateau", "stuck", "muscle", "train",
            "תוכנית", "אימון", "סטים", "נפח", "התקדמות", "שריר");
    private static final List<String> BODY_WORDS = Arrays.asList(
            "weigh", "body weight", "my weight", "waist", "hips", "measurement", "scale", "body fat", "lean mass",
            "lighter", "tape", "משקל גוף", "היקף");
    private static final List<String> APP_WORDS = Arrays.asList(
            "button", "where is", "where do i", "how do i change", "setting", "screen", "menu", "the app", "tab ",
            "dark mode", "language", "units", "כפתור", "הגדרות");
    private static final List<String> DETAIL_WORDS = Arrays.asList(
            "in detail", "detailed", "explain more", "more detail", "in depth", "longer answer", "step by step",
            "elaborate", "בפירוט", "תסביר יותר", "בהרחבה");
    /** Words that say nothing about which exercise is meant. */
    private static final Set<String> GENERIC = new HashSet<>(Arrays.asList(
            "barbell", "dumbbell", "machine", "cable", "seated", "standing", "lying", "bodyweight", "with", "the",
            "and", "smith", "assisted", "weighted"));

    private QuestionTopics(boolean nutrition, boolean recovery, boolean program, boolean body, boolean appHelp,
                           List<String> exerciseIds, boolean detailed) {
        this.nutrition = nutrition;
        this.recovery = recovery;
        this.program = program;
        this.body = body;
        this.appHelp = appHelp;
        this.exerciseIds = exerciseIds;
        this.detailed = detailed;
    }

    /**
     * @param known exercises from the user's plan and history; they win a tie,
     *              so "my bench" means the bench press the user really does
     */
    public static QuestionTopics of(String question, Set<String> known) {
        String text = " " + question.toLowerCase(Locale.ROOT) + " ";
        boolean nutrition = containsAny(text, NUTRITION_WORDS);
        boolean recovery = containsAny(text, RECOVERY_WORDS);
        boolean program = containsAny(text, PROGRAM_WORDS);
        boolean body = containsAny(text, BODY_WORDS);
        List<String> exercises = exercisesIn(text, known);
        boolean nothing = !nutrition && !recovery && !program && !body && exercises.isEmpty();
        // A question about the app itself gets no personal data at all.
        boolean appHelp = nothing && containsAny(text, APP_WORDS);
        // A general question gets a short view of the program and of recovery.
        return new QuestionTopics(nutrition, recovery || (nothing && !appHelp), program || (nothing && !appHelp),
                body, appHelp, exercises, containsAny(text, DETAIL_WORDS));
    }

    /** The weekly review always looks at the program and recovery. */
    public static QuestionTopics weeklyReview() {
        return new QuestionTopics(true, true, true, true, false, new ArrayList<String>(), false);
    }

    private static boolean containsAny(String text, List<String> words) {
        for (String word : words) {
            if (text.contains(word)) {
                return true;
            }
        }
        return false;
    }

    static List<String> exercisesIn(String text, Set<String> known) {
        String[] words = text.replaceAll("[^\\p{L}\\p{N} ]", " ").split("\\s+");
        Set<String> questionWords = new HashSet<>();
        for (String word : words) {
            questionWords.add(stem(word));
        }
        List<String> found = new ArrayList<>();
        List<Integer> scores = new ArrayList<>();
        for (Exercise exercise : ExerciseCatalog.all()) {
            int matched = 0;
            int needed = 0;
            for (String part : exercise.getName().toLowerCase(Locale.ROOT).split("[^a-z0-9]+")) {
                if (part.length() < 3 || GENERIC.contains(part)) {
                    continue;
                }
                needed++;
                if (questionWords.contains(stem(part))) {
                    matched++;
                }
            }
            if (needed == 0 || matched == 0) {
                continue;
            }
            // All important words, or the main word of an exercise the user really does ("my bench").
            boolean full = matched == needed;
            boolean usual = known.contains(exercise.getId()) && matched * 2 >= needed;
            if (!full && !usual) {
                continue;
            }
            int score = matched * 10 + (full ? 5 : 0) + (known.contains(exercise.getId()) ? 3 : 0) - needed;
            int at = 0;
            while (at < scores.size() && scores.get(at) >= score) {
                at++;
            }
            found.add(at, exercise.getId());
            scores.add(at, score);
        }
        return new ArrayList<>(found.subList(0, Math.min(MAX_EXERCISES, found.size())));
    }

    /** "presses" and "press", "squats" and "squat" are the same word here. */
    static String stem(String word) {
        if (word.endsWith("sses")) {
            return word.substring(0, word.length() - 2);
        }
        if (word.length() > 3 && word.endsWith("s") && !word.endsWith("ss")) {
            return word.substring(0, word.length() - 1);
        }
        return word;
    }
}
