package com.liftlogic.app.core.export;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import com.liftlogic.app.core.model.Workout;

/**
 * Everything the account holds as one JSON file. The documents are copied as they are saved in the
 * cloud, field by field, so a field that is added to the app later is in the file without a change here.
 */
public final class AccountFile {

    /** Grows only when an older reader could not understand the file any more. */
    static final int FORMAT = 1;
    private static final String TIME = "exportedAt";
    /** The name of the collection in the cloud. */
    private static final String WORKOUTS = "workouts";

    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping()
            .serializeSpecialFloatingPointValues().create();

    private AccountFile() {
    }

    /**
     * @param report      the history in a few numbers, to compare two files
     * @param collections the documents of every collection by its name in the cloud
     */
    public static String write(DataReport report, Object profile, Map<String, List<Object>> collections, Instant now) {
        Map<String, Object> file = new LinkedHashMap<>();
        file.put("app", "LiftLogic");
        file.put("format", FORMAT);
        file.put(TIME, now.toString());
        file.put("units", "Weights are in kg, lengths in cm, times in milliseconds since 1970-01-01 UTC, "
                + "epochDay is days since 1970-01-01");
        file.put("report", report);
        file.put("profile", profile);
        file.putAll(collections);
        return JSON.toJson(file);
    }

    /** The history of a written file, read again from its text. */
    static DataReport reportOf(String text) {
        List<Workout> workouts = new ArrayList<>();
        for (JsonElement workout : JsonParser.parseString(text).getAsJsonObject().getAsJsonArray(WORKOUTS)) {
            workouts.add(JSON.fromJson(workout, Workout.class));
        }
        return DataReport.of(workouts);
    }

    /** The same text for two files with the same content, whenever they were made and in whatever order the fields are. */
    static String fingerprint(String text) {
        JsonObject file = JsonParser.parseString(text).getAsJsonObject();
        file.remove(TIME);
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(sorted(file).toString().getBytes(StandardCharsets.UTF_8));
            return new BigInteger(1, hash).toString(16);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static JsonElement sorted(JsonElement value) {
        if (value.isJsonArray()) {
            JsonArray list = new JsonArray();
            for (JsonElement part : value.getAsJsonArray()) {
                list.add(sorted(part));
            }
            return list;
        }
        if (!value.isJsonObject()) {
            return value;
        }
        JsonObject result = new JsonObject();
        for (String name : new TreeSet<>(value.getAsJsonObject().keySet())) {
            result.add(name, sorted(value.getAsJsonObject().get(name)));
        }
        return result;
    }
}
