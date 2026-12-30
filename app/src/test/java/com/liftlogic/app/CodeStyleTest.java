package com.liftlogic.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.BeforeClass;
import org.junit.Test;

/**
 * The style of the sources, checked with every test run instead of a separate tool.
 * <p>
 * Some old classes are longer than the limit. They are listed with their size of today:
 * they may become shorter, but not longer, and a class that fits the limit leaves the list.
 */
public class CodeStyleTest {
    private static final int MAX_CLASS_LINES = 400;
    private static final int MAX_METHOD_LINES = 50;
    private static final int MAX_LINE_LENGTH = 130;

    private static final Map<String, Integer> LONG_CLASSES = new TreeMap<>();
    private static final Map<String, Integer> LONG_METHODS = new TreeMap<>();

    /** A method or constructor of a top-level or nested class. */
    private static final Pattern METHOD = Pattern.compile(
            "^( {4}| {8})(?:@\\w+ )*(?:(?:public|protected|private|static|final|abstract|synchronized|<\\w+>) )*"
                    + "(?:[\\w.]+(?:<.*>)?(?:\\[])* )?(\\w+)\\(.*");
    private static final Pattern STATEMENT_START = Pattern.compile("^\\s*(?:return|new|else|throw|if|for|while|switch|"
            + "case|super|this|do|try)\\b.*");

    private static final Map<Path, List<String>> SOURCES = new TreeMap<>();

    static {
        LONG_CLASSES.put("BodyRepository", 581);
        LONG_CLASSES.put("CoachPacket", 523);
        LONG_CLASSES.put("CoachRouter", 523);
        LONG_CLASSES.put("MediaStage", 418);
        LONG_CLASSES.put("MyAiActivity", 416);
        LONG_CLASSES.put("ProgressAnalytics", 550);
        LONG_CLASSES.put("ReadinessEngine", 510);
        LONG_CLASSES.put("RestTimerService", 404);
        LONG_CLASSES.put("StrengthRecordActivity", 510);
        LONG_CLASSES.put("UserProfile", 512);
        LONG_METHODS.put("AiState.fromJson", 68);
        LONG_METHODS.put("BarChartView.onDraw", 53);
        LONG_METHODS.put("BodyRepository.run", 71);
        LONG_METHODS.put("BuiltInAiProvider.stream", 66);
        LONG_METHODS.put("CheckInActivity.save", 60);
        LONG_METHODS.put("CoachPacket.food", 54);
        LONG_METHODS.put("CoachRouter.builtIn", 55);
        LONG_METHODS.put("CoachRouter.ownFailed", 74);
        LONG_METHODS.put("ErrorClassifier.gemini", 55);
        LONG_METHODS.put("ExerciseFit.score", 63);
        LONG_METHODS.put("ExerciseSummary.of", 58);
        LONG_METHODS.put("GlassTabBar.addTab", 53);
        LONG_METHODS.put("GoogleAuthFlow.start", 87);
        LONG_METHODS.put("HealthCache.load", 68);
        LONG_METHODS.put("HttpAiProvider.runStream", 73);
        LONG_METHODS.put("LiftComparison.of", 68);
        LONG_METHODS.put("LineChartView.onDraw", 60);
        LONG_METHODS.put("MainActivity.onCreate", 64);
        LONG_METHODS.put("NutritionTargets.compute", 85);
        LONG_METHODS.put("PlateCalculator.solve", 56);
        LONG_METHODS.put("ReadinessActivity.render", 52);
        LONG_METHODS.put("ReadinessEngine.autonomic", 82);
        LONG_METHODS.put("ReadinessEngine.load", 70);
        LONG_METHODS.put("ReadinessLoader.load", 55);
        LONG_METHODS.put("StreamParsers.anthropic", 51);
        LONG_METHODS.put("StrengthRecordActivity.build", 51);
        LONG_METHODS.put("WorkoutMerge.merge", 57);
    }

    @BeforeClass
    public static void readSources() throws IOException {
        for (String root : new String[]{"src/main/java", "src/debug/java", "src/release/java", "src/test/java"}) {
            Path folder = Paths.get(root);
            if (!Files.isDirectory(folder)) {
                continue;
            }
            try (Stream<Path> files = Files.walk(folder)) {
                for (Path file : files.filter(f -> f.toString().endsWith(".java")).collect(Collectors.toList())) {
                    SOURCES.put(file, Files.readAllLines(file, StandardCharsets.UTF_8));
                }
            }
        }
        assertTrue("The sources were not found", SOURCES.size() > 100);
    }

    /** A text in quotes does not count: a sentence is easier to read whole. */
    @Test
    public void linesFitTheScreen() {
        assertNoLines("longer than " + MAX_LINE_LENGTH + " characters",
                line -> withoutTexts(line).length() > MAX_LINE_LENGTH && !line.startsWith("import "));
    }

    @Test
    public void everyStatementHasItsOwnLine() {
        assertNoLines("with two statements", line -> {
            String code = withoutTexts(line);
            boolean isFor = code.matches(".*\\bfor \\(.*");
            boolean isBlock = code.matches(".*(?:\\)|->|\\belse|\\btry|\\bdo)\\s*\\{\\s*[^\\s}].*;.*");
            return !isFor && code.matches(".*;\\s*[^\\s})].*") || isBlock;
        });
    }

    @Test
    public void importsNameOneClass() {
        assertNoLines("with a star import", line -> line.matches("import (?!static).*\\*;"));
    }

    @Test
    public void noTabsAndNoSpacesAtTheEnd() {
        assertNoLines("with a tab or a space at the end", line -> line.contains("\t") || line.endsWith(" "));
    }

    @Test
    public void classesStayShort() {
        Map<String, Integer> tooLong = new TreeMap<>();
        for (Map.Entry<Path, List<String>> source : SOURCES.entrySet()) {
            if (isMain(source.getKey()) && source.getValue().size() > MAX_CLASS_LINES) {
                tooLong.put(className(source.getKey()), source.getValue().size());
            }
        }
        assertOnlyShrinking("lines in the class", LONG_CLASSES, tooLong);
    }

    @Test
    public void methodsStayShort() {
        Map<String, Integer> tooLong = new TreeMap<>();
        for (Map.Entry<Path, List<String>> source : SOURCES.entrySet()) {
            if (isMain(source.getKey())) {
                for (Map.Entry<String, Integer> method : methods(source.getValue()).entrySet()) {
                    if (method.getValue() > MAX_METHOD_LINES) {
                        tooLong.put(className(source.getKey()) + "." + method.getKey(), method.getValue());
                    }
                }
            }
        }
        assertOnlyShrinking("lines in the method", LONG_METHODS, tooLong);
    }

    /** The core is plain Java, and a screen does not talk to Firestore itself. */
    @Test
    public void layersStaySeparate() {
        List<String> found = new ArrayList<>();
        for (Map.Entry<Path, List<String>> source : SOURCES.entrySet()) {
            String file = source.getKey().toString().replace('\\', '/');
            for (String line : source.getValue()) {
                boolean android = line.matches("import (static )?(android|androidx|com\\.google\\.(firebase|android))\\..*");
                if (file.startsWith("src/main") && file.contains("/core/") && android
                        || file.startsWith("src/main") && file.contains("/ui/")
                        && line.startsWith("import com.google.firebase.firestore.")) {
                    found.add(file + ": " + line);
                }
            }
        }
        assertEquals("", String.join("\n", found));
    }

    private interface Rule {
        boolean isBroken(String line);
    }

    private static void assertNoLines(String what, Rule rule) {
        List<String> found = new ArrayList<>();
        for (Map.Entry<Path, List<String>> source : SOURCES.entrySet()) {
            List<String> lines = source.getValue();
            for (int i = 0; i < lines.size(); i++) {
                if (rule.isBroken(lines.get(i))) {
                    found.add(source.getKey() + ":" + (i + 1) + " " + lines.get(i).trim());
                }
            }
        }
        assertEquals("Lines " + what, "", String.join("\n", found));
    }

    private static void assertOnlyShrinking(String what, Map<String, Integer> allowed, Map<String, Integer> found) {
        List<String> problems = new ArrayList<>();
        for (Map.Entry<String, Integer> item : found.entrySet()) {
            int limit = allowed.getOrDefault(item.getKey(), 0);
            if (item.getValue() > limit) {
                problems.add(item.getKey() + " has " + item.getValue() + " " + what + ", allowed " + limit);
            }
        }
        for (String name : allowed.keySet()) {
            if (!found.containsKey(name)) {
                problems.add(name + " is short now, take it out of the list");
            }
        }
        Collections.sort(problems);
        assertEquals("", String.join("\n", problems));
    }

    private static boolean isMain(Path file) {
        return file.startsWith(Paths.get("src", "main"));
    }

    private static String className(Path file) {
        return file.getFileName().toString().replace(".java", "");
    }

    /** The code of a line without the texts in quotes and without a comment. */
    private static String withoutTexts(String line) {
        String code = line.replaceAll("\"(?:\\\\.|[^\"\\\\])*\"", "x").replaceAll("'(?:\\\\.|[^'\\\\])*'", "x");
        if (code.trim().startsWith("*") || code.trim().startsWith("/*")) {
            return "";
        }
        int comment = code.indexOf("//");
        return comment < 0 ? code : code.substring(0, comment);
    }

    /** The length of every method, from its first line to its closing brace. */
    private static Map<String, Integer> methods(List<String> lines) {
        Map<String, Integer> found = new TreeMap<>();
        for (int i = 0; i < lines.size(); i++) {
            Matcher method = METHOD.matcher(lines.get(i));
            if (!method.matches() || STATEMENT_START.matcher(lines.get(i)).matches()) {
                continue;
            }
            int open = i;
            while (open < lines.size() - 1 && !lines.get(open).matches(".*[{;]")) {
                open++;
            }
            if (!lines.get(open).endsWith("{")) {
                continue;
            }
            int end = lines.subList(open, lines.size()).indexOf(method.group(1) + "}");
            if (end > 0) {
                found.merge(method.group(2), open + end - i + 1, Math::max);
            }
        }
        return found;
    }
}
