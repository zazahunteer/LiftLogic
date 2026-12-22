package com.liftlogic.app.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.Test;

import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.MuscleRegion;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

/**
 * The pictures of the exercises: every exercise of the catalog has its row in exercise_pictures.csv and its
 * entry in index.json, with an author and a licence. The picture files are not in git (their licence does not
 * allow it), so the test of the files is skipped until the import script has run.
 */
public class ExerciseMediaIndexTest {
    private static final File FOLDER = new File("src/main/assets/exercise_media");
    private static final File TABLE = new File("../tools/exercise_media/exercise_pictures.csv");

    private static String read(File file) throws IOException {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    private static Map<String, JsonObject> entries() throws IOException {
        Map<String, JsonObject> entries = new LinkedHashMap<>();
        for (JsonElement item : JsonParser.parseString(read(new File(FOLDER, "index.json")))
                .getAsJsonObject().getAsJsonArray("items")) {
            JsonObject entry = item.getAsJsonObject();
            String id = entry.get("exerciseId").getAsString();
            assertEquals(id + " is listed twice", null, entries.put(id, entry));
        }
        return entries;
    }

    /** The columns before the review text: id, name, picture, swap, show, position. None of them has a comma. */
    private static Map<String, List<String>> table() throws IOException {
        Map<String, List<String>> rows = new LinkedHashMap<>();
        String[] lines = read(TABLE).split("\r?\n");
        assertTrue(lines[0], lines[0].startsWith("exercise_id,name,picture_id,swap,show,position,"));
        for (String line : Arrays.asList(lines).subList(1, lines.length)) {
            List<String> cells = Arrays.asList(line.split(",", 7));
            assertEquals(cells.get(0) + " is listed twice", null, rows.put(cells.get(0), cells));
        }
        return rows;
    }

    private static Set<String> catalog() {
        Set<String> ids = new HashSet<>();
        for (Exercise exercise : ExerciseCatalog.all()) {
            ids.add(exercise.getId());
        }
        return ids;
    }

    @Test
    public void everyExerciseHasARowAndAnEntry() throws IOException {
        assertEquals(catalog(), table().keySet());
        assertEquals(catalog(), entries().keySet());
        for (List<String> row : table().values()) {
            assertEquals("the name of " + row.get(0), ExerciseCatalog.byId(row.get(0)).getName(), row.get(1));
        }
    }

    @Test
    public void everyPictureHasAnAuthorAndALicenceAndNobodyClaimsAReview() throws IOException {
        for (Map.Entry<String, JsonObject> item : entries().entrySet()) {
            JsonObject entry = item.getValue();
            assertEquals(item.getKey(), "Exercise data by RepDB (repdb.co)", entry.get("source").getAsString());
            assertFalse(item.getKey(), entry.get("license").getAsString().isEmpty());
            // Only a coach may change this, and none has looked at the pictures yet.
            assertFalse(item.getKey(), entry.get("verified").getAsBoolean());
            assertFalse(item.getKey() + " has a clip", entry.has("clip"));
        }
    }

    @Test
    public void onePictureIsAllowedOnlyWhereTheTableSaysSo() throws IOException {
        Map<String, List<String>> table = table();
        for (Map.Entry<String, JsonObject> item : entries().entrySet()) {
            String show = table.get(item.getKey()).get(4);
            assertTrue(item.getKey() + " " + show, Arrays.asList("both", "first", "second").contains(show));
            assertEquals(item.getKey(), show, item.getValue().get("show").getAsString());
            assertEquals(item.getKey(), show.equals("both"), item.getValue().has("finish"));
            String position = table.get(item.getKey()).get(5);
            assertEquals(item.getKey(), position, item.getValue().get("position").getAsString());
            // Throws for a word the screen has no caption for.
            ExerciseMedia.Position.valueOf(position.toUpperCase(Locale.ROOT));
        }
    }

    @Test
    public void everyListedFileExists() throws IOException {
        List<String> files = new ArrayList<>();
        for (JsonObject entry : entries().values()) {
            for (String key : new String[]{"poster", "start", "finish"}) {
                if (entry.has(key)) {
                    files.add(entry.get(key).getAsString());
                }
            }
        }
        for (MuscleRegion region : MuscleRegion.values()) {
            files.add("muscle_" + region.name().toLowerCase(Locale.ROOT) + ".webp");
        }
        assumeTrue("The exercise pictures are not here. README says how to get them.",
                new File(FOLDER, files.get(0)).isFile());
        for (String file : files) {
            assertTrue(file + " is missing", new File(FOLDER, file).isFile());
        }
    }

    /** A debug build once had its own index with old figures, which hid the new pictures. */
    @Test
    public void debugBuildShowsTheSamePictures() {
        assertTrue(!new File("src/debug/assets/exercise_media/development.json").exists());
    }
}
