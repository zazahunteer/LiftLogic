package com.liftlogic.app.core.imports;

import com.liftlogic.app.core.model.Equipment;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.ExerciseInfo;
import com.liftlogic.app.core.model.ExerciseLibrary;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Finds the exercise of the library behind a name of another app: "Bench Press (Barbell)" is the
 * Barbell Bench Press. The order of the words does not matter, their meaning does: a Smith machine or a
 * bare "Bench Press", which may be a barbell or dumbbells, is not guessed. The user chooses those.
 */
final class ExerciseNames {
    private static final Map<String, String> SAME_WORD = new HashMap<>();
    /** The words that only name the equipment, and the equipment they mean. */
    private static final Map<String, Set<Equipment>> TOOLS = new HashMap<>();
    private static final Set<String> ENDS_WITH_S = new HashSet<>(Arrays.asList("biceps", "triceps", "abs"));

    static {
        String[][] same = {{"bicep", "biceps"}, {"tricep", "triceps"}, {"db", "dumbbell"}, {"bb", "barbell"},
                {"kb", "kettlebell"}, {"flye", "fly"}, {"flie", "fly"}, {"pullup", "pull up"}, {"pushup", "push up"},
                {"chinup", "chin up"}, {"situp", "sit up"}, {"stepup", "step up"}, {"pullapart", "pull apart"},
                {"skullcrusher", "skull crusher"}, {"deadbug", "dead bug"}};
        for (String[] pair : same) {
            SAME_WORD.put(pair[0], pair[1]);
        }
        TOOLS.put("barbell", Collections.singleton(Equipment.BARBELL));
        TOOLS.put("dumbbell", Collections.singleton(Equipment.DUMBBELLS));
        TOOLS.put("cable", Collections.singleton(Equipment.CABLE));
        TOOLS.put("machine", Collections.singleton(Equipment.MACHINES));
        TOOLS.put("kettlebell", Collections.singleton(Equipment.KETTLEBELL));
        TOOLS.put("band", Collections.singleton(Equipment.BANDS));
        TOOLS.put("bodyweight", new HashSet<>(Arrays.asList(Equipment.BODYWEIGHT, Equipment.PULLUP_BAR, Equipment.DIP_BARS)));
    }

    /** One name of an exercise as a set of words. */
    private static final class Name {
        final Exercise exercise;
        final Set<String> words;

        Name(Exercise exercise, String text) {
            this.exercise = exercise;
            words = words(text);
        }
    }

    private final List<Name> names = new ArrayList<>();

    ExerciseNames() {
        for (Exercise exercise : ExerciseCatalog.all()) {
            names.add(new Name(exercise, exercise.getName()));
            ExerciseInfo info = ExerciseLibrary.of(exercise.getId());
            for (String alias : info == null ? Collections.<String>emptyList() : info.getAliases()) {
                names.add(new Name(exercise, alias));
            }
        }
    }

    /** @return the id of the exercise, or null when no exercise or more than one fits */
    String find(String text) {
        Set<String> wanted = words(text);
        if (wanted.isEmpty()) {
            return null;
        }
        Set<String> found = new HashSet<>();
        for (Name name : names) {
            if (name.words.equals(wanted)) {
                found.add(name.exercise.getId());
            }
        }
        if (found.isEmpty()) {
            Set<String> movement = withoutTools(wanted);
            for (Name name : names) {
                if (withoutTools(name.words).equals(movement) && toolsFit(wanted, name.exercise.getEquipment())) {
                    found.add(name.exercise.getId());
                }
            }
        }
        return found.size() == 1 ? found.iterator().next() : null;
    }

    private static boolean toolsFit(Set<String> words, Equipment equipment) {
        for (String word : words) {
            Set<Equipment> meant = TOOLS.get(word);
            if (meant != null && !meant.contains(equipment)) {
                return false;
            }
        }
        return true;
    }

    private static Set<String> withoutTools(Set<String> words) {
        Set<String> result = new HashSet<>(words);
        result.removeAll(TOOLS.keySet());
        return result;
    }

    private static Set<String> words(String text) {
        Set<String> result = new HashSet<>();
        for (String part : text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) {
            String word = SAME_WORD.getOrDefault(singular(part), singular(part));
            result.addAll(Arrays.asList(word.split(" ")));
        }
        result.remove("");
        // A curl is a biceps curl unless it says otherwise.
        if (result.contains("curl")) {
            result.remove("biceps");
        }
        return result;
    }

    private static String singular(String word) {
        if (word.length() < 4 || !word.endsWith("s") || ENDS_WITH_S.contains(word)) {
            return word;
        }
        if (word.endsWith("ches") || word.endsWith("sses")) {
            return word.substring(0, word.length() - 2);
        }
        return word.endsWith("ss") ? word : word.substring(0, word.length() - 1);
    }
}
