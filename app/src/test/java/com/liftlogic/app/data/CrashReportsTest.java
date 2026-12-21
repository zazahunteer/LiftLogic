package com.liftlogic.app.data;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** What a crash report may say about a person: nothing. */
public class CrashReportsTest {
    private static final String SECRET = "users/abc/secret";

    @Test
    public void theMessageIsLeftOutOfEveryCause() {
        Exception deepest = new IllegalArgumentException(SECRET);
        Exception middle = new IOException("no access to " + SECRET, deepest);
        Exception error = new RuntimeException(middle);
        error.addSuppressed(new IllegalStateException(SECRET));

        Throwable copy = SafeError.of(error);

        StringWriter all = new StringWriter();
        copy.printStackTrace(new PrintWriter(all, true));
        assertFalse(all.toString(), all.toString().contains("secret"));
        assertEquals("java.lang.RuntimeException", copy.getMessage());
        assertEquals("java.io.IOException", copy.getCause().getMessage());
        assertEquals("java.lang.IllegalArgumentException", copy.getCause().getCause().getMessage());
        assertNull(copy.getCause().getCause().getCause());
    }

    @Test
    public void thePlaceInTheCodeStays() {
        Exception cause = new IllegalArgumentException(SECRET);
        Exception error = new IllegalStateException(SECRET, cause);

        Throwable copy = SafeError.of(error);

        assertArrayEquals(error.getStackTrace(), copy.getStackTrace());
        assertArrayEquals(cause.getStackTrace(), copy.getCause().getStackTrace());
    }

    @Test
    public void aChainThatLeadsBackToItsStartEnds() {
        Exception first = new Exception(SECRET);
        Exception second = new Exception(SECRET, first);
        first.initCause(second);

        Throwable copy = SafeError.of(first);

        assertNull(copy.getCause().getCause());
    }

    /** Crashlytics can also be told who the user is and what they did. This app never does that. */
    @Test
    public void nothingIsAddedToAReport() throws IOException {
        try (Stream<Path> files = Files.walk(Paths.get("src"))) {
            List<Path> sources = files.filter(file -> file.toString().endsWith(".java")
                    && !file.endsWith("CrashReportsTest.java")).collect(Collectors.toList());
            assertTrue("The sources were not found", sources.size() > 100);
            for (Path file : sources) {
                String code = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
                for (String call : new String[]{"setUserId(", "setCustomKey", "recordException("}) {
                    assertFalse(file + " calls " + call, code.contains(call));
                }
                assertFalse(file + " writes into the log of a report",
                        code.replaceAll("\\s", "").matches("(?s).*[cC]rashlytics(\\.getInstance\\(\\))?\\.log\\(.*"));
            }
        }
    }

    @Test
    public void nothingIsCollectedBeforeTheUserAgrees() throws IOException {
        String manifest = new String(Files.readAllBytes(Paths.get("src/main/AndroidManifest.xml")),
                StandardCharsets.UTF_8);
        assertTrue(manifest.replaceAll("\\s+", " ").contains(
                "android:name=\"firebase_crashlytics_collection_enabled\" android:value=\"false\""));
    }

    /** Google Analytics would come with its own data about the user. */
    @Test
    public void thereIsNoAnalytics() throws IOException {
        String build = new String(Files.readAllBytes(Paths.get("build.gradle.kts")), StandardCharsets.UTF_8);
        assertFalse(build.contains("firebase-analytics"));
    }
}
