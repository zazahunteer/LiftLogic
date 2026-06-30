package com.liftlogic.app.core.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.Reader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What a person reads about the built-in exercises, in one language: res/raw/exercises.json and its
 * translations. The facts (muscles, movement, loading) are the same in every language and stay in
 * {@link ExerciseLibrary}.
 * <p>
 * An entry has "steps" (keyword, direction, keyword, direction…) or plain "cues", maybe a "note" about the
 * muscle emphasis, and in a translation the "name" and other names for the search, "aka".
 */
public final class ExerciseTexts {

    /** One phase of the movement: a short keyword and one direction. */
    public static final class Step {
        /** For example "Set up", or null when the cues of this exercise are not split by phase. */
        public final String label;
        public final String text;

        Step(String label, String text) {
            this.label = label;
            this.text = text;
        }
    }

    /** The texts of one exercise. */
    public static final class Entry {
        /** The translated name, or null when the English one of the catalog is used. */
        public final String name;
        public final List<String> aliases;
        /** Two to four short technique cues. */
        public final List<Step> steps;
        /** One sentence on what changes the muscle emphasis or the setup, or null. */
        public final String note;

        private Entry(JsonObject json) {
            name = json.has("name") ? json.get("name").getAsString() : null;
            note = json.has("note") ? json.get("note").getAsString() : null;
            aliases = Collections.unmodifiableList(strings(json, "aka"));
            List<Step> list = new ArrayList<>();
            List<String> phases = strings(json, "steps");
            for (int i = 0; i + 1 < phases.size(); i += 2) {
                list.add(new Step(phases.get(i), phases.get(i + 1)));
            }
            for (String cue : strings(json, "cues")) {
                list.add(new Step(null, cue));
            }
            steps = Collections.unmodifiableList(list);
        }

        private static List<String> strings(JsonObject json, String key) {
            List<String> list = new ArrayList<>();
            JsonArray array = json.getAsJsonArray(key);
            if (array != null) {
                for (JsonElement item : array) {
                    list.add(item.getAsString());
                }
            }
            return list;
        }
    }

    private final Map<String, Entry> entries = new HashMap<>();

    public ExerciseTexts(Reader json) {
        for (Map.Entry<String, JsonElement> item : JsonParser.parseReader(json).getAsJsonObject().entrySet()) {
            entries.put(item.getKey(), new Entry(item.getValue().getAsJsonObject()));
        }
    }

    /** The texts of a built-in exercise, or null for the user's own. */
    public Entry of(String id) {
        return entries.get(id);
    }

    /** The name in this language. The user's own exercises keep the name they were given. */
    public String name(Exercise exercise) {
        Entry entry = of(exercise.getId());
        return entry == null || entry.name == null ? exercise.getName() : entry.name;
    }

    /** Like {@link ExerciseLibrary#matches}, and also by the names in this language. */
    public boolean matches(Exercise exercise, String query) {
        if (ExerciseLibrary.matches(exercise, query)) {
            return true;
        }
        Entry entry = of(exercise.getId());
        if (entry == null || entry.name == null) {
            return false;
        }
        String wanted = ExerciseLibrary.normalise(query);
        if (ExerciseLibrary.startsAWord(entry.name, wanted)) {
            return true;
        }
        for (String alias : entry.aliases) {
            if (ExerciseLibrary.startsAWord(alias, wanted)) {
                return true;
            }
        }
        return false;
    }
}
