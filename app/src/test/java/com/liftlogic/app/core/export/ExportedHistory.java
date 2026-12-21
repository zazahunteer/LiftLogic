package com.liftlogic.app.core.export;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import com.liftlogic.app.core.engine.WorkoutMerge;
import com.liftlogic.app.core.model.Workout;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/** Reads the file of Your data > Everything on the computer. The file is private and never belongs in git. */
public final class ExportedHistory {
    /** The environment variable with the full path of the file. */
    private static final String VARIABLE = "LIFTLOGIC_EXPORT";

    private ExportedHistory() {
    }

    /** @return the file the owner named, or null: then there is nothing to check */
    public static Path file() {
        String name = System.getenv(VARIABLE);
        return name == null || name.isEmpty() ? null : Paths.get(name);
    }

    public static List<Workout> workouts(Path file) throws Exception {
        String text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        List<Workout> result = new ArrayList<>();
        for (JsonElement item : new Gson().fromJson(text, JsonObject.class).getAsJsonArray("workouts")) {
            Workout workout = new Gson().fromJson(item, Workout.class);
            WorkoutMerge.normalize(workout);
            result.add(workout);
        }
        return result;
    }
}
