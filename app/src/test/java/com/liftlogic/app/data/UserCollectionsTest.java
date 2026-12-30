package com.liftlogic.app.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.export.AccountFile;
import com.liftlogic.app.core.export.DataReport;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Nothing of the user may be forgotten by the export or by the deletion of the account. */
public class UserCollectionsTest {

    /** These are not under users/{uid}. */
    private static final List<String> SHARED = Arrays.asList("users", "groups", "groupCodes", "members", "config");

    @Test
    public void everyCollectionInTheCodeIsInTheList() throws Exception {
        Set<String> used = new TreeSet<>();
        List<Path> sources;
        try (Stream<Path> files = Files.walk(Paths.get("src/main/java"))) {
            sources = files.filter(file -> file.toString().endsWith(".java")).collect(Collectors.toList());
        }
        Pattern call = Pattern.compile("\\.collection\\(\"(\\w+)\"\\)");
        for (Path source : sources) {
            Matcher matcher = call.matcher(new String(Files.readAllBytes(source), StandardCharsets.UTF_8));
            while (matcher.find()) {
                used.add(matcher.group(1));
            }
        }
        used.removeAll(SHARED);
        assertTrue("the search found nothing", used.size() >= 5);
        assertEquals(used, new TreeSet<>(UserCollections.ALL));
    }

    @Test
    public void theFileKeepsFieldsThisVersionDoesNotKnow() {
        Map<String, List<Object>> all = Collections.singletonMap("days",
                Collections.singletonList(Collections.singletonMap("fieldOfTheFuture", 7L)));
        String file = AccountFile.write(DataReport.of(new ArrayList<>()), Collections.singletonMap("name", "Дана דנה"), all, Instant.EPOCH);
        assertTrue(file, file.contains("\"fieldOfTheFuture\": 7"));
        assertTrue(file, file.contains("Дана דנה"));
        assertTrue(file, file.contains("\"exportedAt\": \"1970-01-01T00:00:00Z\""));
    }
}
