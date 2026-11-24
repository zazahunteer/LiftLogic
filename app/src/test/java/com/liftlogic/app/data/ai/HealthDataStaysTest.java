package com.liftlogic.app.data.ai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/** What a watch, a scale or a food app sent never reaches an AI: the code of the AI does not even know these classes. */
public class HealthDataStaysTest {
    private static final String[] FROM_HEALTH_CONNECT = {"HealthConnect", "HealthReadResult", "HealthMemory", "HealthRecords",
            "WatchReader", "WorkoutPulse", "OtherActivity", "WorkoutSharing", "SharedWorkout", ".data.health.",
            ".core.health."};

    @Test
    public void theCodeOfTheAiReadsNoHealthConnectData() throws IOException {
        List<String> found = new ArrayList<>();
        File[] files = folder().listFiles((parent, name) -> name.endsWith(".java"));
        assertTrue("the AI code was not found", files != null && files.length > 0);
        for (File file : files) {
            String code = withoutComments(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
            for (String name : FROM_HEALTH_CONNECT) {
                if (code.contains(name)) {
                    found.add(file.getName() + " uses " + name);
                }
            }
        }
        assertEquals(new ArrayList<>(), found);
    }

    private static String withoutComments(String code) {
        return code.replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//[^\n]*", "");
    }

    /** Gradle runs the tests in the folder of the module, Android Studio sometimes in the folder of the project. */
    private static File folder() {
        String path = "src/main/java/com/liftlogic/app/data/ai";
        File inModule = new File(path);
        return inModule.isDirectory() ? inModule : new File("app/" + path);
    }
}
