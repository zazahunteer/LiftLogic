package com.liftlogic.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Equipment;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.ExerciseTexts;
import com.liftlogic.app.core.model.LoadConvention;
import com.liftlogic.app.core.model.MovementPattern;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.MuscleRegion;

import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import javax.xml.parsers.DocumentBuilderFactory;

/** What the screens say comes from the resources, and nothing is missing there. */
public class LanguageTest {
    private static final File RES = new File("src/main/res");
    private static final Pattern PLACEHOLDER = Pattern.compile("%(?:\\d+\\$)?[\\d.]*[sd]|%%");
    private static final String[] PHASED = {"bench_press", "db_bench_press", "incline_db_press",
            "machine_chest_press", "dip", "push_up", "cable_fly", "barbell_row", "lat_pulldown", "pull_up", "squat",
            "romanian_deadlift", "overhead_press", "deadlift"};

    @Test
    public void labelArraysFollowTheConstantsOfCore() throws Exception {
        assertEquals(labels(MuscleGroup.values(), MuscleGroup::getLabel), array("label_muscles"));
        assertEquals(labels(MuscleRegion.values(), MuscleRegion::getLabel), array("label_regions"));
        assertEquals(labels(MovementPattern.values(), MovementPattern::getLabel), array("label_patterns"));
        assertEquals(labels(Equipment.values(), Equipment::getLabel), array("label_equipment"));
        assertEquals(labels(LoadConvention.values(), LoadConvention::getLabel), array("label_loads"));
        assertEquals(labels(DayPlan.Kind.values(), DayPlan.Kind::getLabel), array("label_days"));
    }

    @Test
    public void everyExerciseHasTwoToFourShortCues() throws IOException {
        for (String folder : new String[]{"raw", "raw-ru", "raw-iw"}) {
            ExerciseTexts texts = exercises(folder);
            for (Exercise exercise : ExerciseCatalog.all()) {
                String where = folder + " " + exercise.getId();
                ExerciseTexts.Entry entry = texts.of(exercise.getId());
                assertNotNull("no texts for " + where, entry);
                assertTrue(where + " needs 2 to 4 cues", entry.steps.size() >= 2 && entry.steps.size() <= 4);
                for (ExerciseTexts.Step step : entry.steps) {
                    assertFalse(where, step.text.trim().isEmpty());
                    assertTrue(where + " cue too long: " + step.text, step.text.length() <= 120);
                }
            }
        }
    }

    @Test
    public void everyExerciseHasItsOwnNameInEveryLanguage() throws IOException {
        ExerciseTexts english = exercises("raw");
        for (Exercise exercise : ExerciseCatalog.all()) {
            assertEquals("the English name comes from the catalog", exercise.getName(), english.name(exercise));
        }
        for (String folder : new String[]{"raw-ru", "raw-iw"}) {
            ExerciseTexts texts = exercises(folder);
            Set<String> names = new HashSet<>();
            for (Exercise exercise : ExerciseCatalog.all()) {
                String where = folder + " " + exercise.getId();
                ExerciseTexts.Entry entry = texts.of(exercise.getId());
                ExerciseTexts.Entry original = english.of(exercise.getId());
                assertTrue(where + " shares its name", entry.name != null && names.add(entry.name));
                assertFalse(where + " has no other names for the search", entry.aliases.isEmpty());
                assertEquals(where, original.steps.size(), entry.steps.size());
                assertEquals(where, original.steps.get(0).label == null, entry.steps.get(0).label == null);
                assertEquals(where, original.note == null, entry.note == null);
            }
        }
    }

    /** A forgotten text would show up in English, a wrong "%1$s" would close the app. */
    @Test
    public void searchFindsAnExerciseByItsNameInTheLanguageOfTheApp() throws IOException {
        for (String folder : new String[]{"raw-ru", "raw-iw"}) {
            ExerciseTexts texts = exercises(folder);
            for (Exercise exercise : ExerciseCatalog.all()) {
                ExerciseTexts.Entry entry = texts.of(exercise.getId());
                assertTrue(entry.name, texts.matches(exercise, entry.name));
                assertTrue(entry.name, texts.matches(exercise, " " + entry.name.toUpperCase() + " "));
                assertTrue(entry.name, texts.matches(exercise, entry.name.replace('ё', 'е')));
                assertTrue(entry.name, texts.matches(exercise, exercise.getName()));
                for (String alias : entry.aliases) {
                    assertTrue(alias, texts.matches(exercise, alias));
                }
            }
        }
        Exercise bench = ExerciseCatalog.byId("bench_press");
        assertTrue(exercises("raw-ru").matches(bench, "лежа"));
        assertFalse(exercises("raw-ru").matches(bench, "присед"));
    }

    @Test
    public void everyTranslationHasAllTextsAndTheSamePlaceholders() throws Exception {
        Map<String, List<String>> english = texts("values");
        for (String folder : new String[]{"values-ru", "values-iw"}) {
            Map<String, List<String>> translated = texts(folder);
            assertEquals(folder, english.keySet(), translated.keySet());
            for (Map.Entry<String, List<String>> text : english.entrySet()) {
                List<String> words = translated.get(text.getKey());
                String where = folder + " " + text.getKey();
                if (text.getKey().startsWith("string-array")) {
                    assertEquals(where, text.getValue().size(), words.size());
                }
                for (String word : words) {
                    assertFalse(where, word.trim().isEmpty());
                    // "one" may say the number in words.
                    if (!word.startsWith("one:")) {
                        assertEquals(where, placeholders(text.getValue()), placeholders(Collections.singletonList(word)));
                    }
                }
            }
        }
    }

    @Test
    public void everyCountHasTheWordFormsOfItsLanguage() throws Exception {
        for (Map.Entry<String, List<String>> text : texts("values-ru").entrySet()) {
            if (text.getKey().startsWith("plurals")) {
                assertEquals(text.getKey(), Arrays.asList("one", "few", "many", "other"), quantities(text.getValue()));
            }
        }
        for (Map.Entry<String, List<String>> text : texts("values-iw").entrySet()) {
            if (text.getKey().startsWith("plurals")) {
                assertEquals(text.getKey(), Arrays.asList("one", "two", "other"), quantities(text.getValue()));
            }
        }
    }

    /** A plain number field of Android drops the comma without a word: "82,5" becomes 825. */
    @Test
    public void aFractionCanBeTypedWithACommaToo() throws Exception {
        for (File file : new File(RES, "layout").listFiles()) {
            NodeList views = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
                    .getElementsByTagName("*");
            for (int i = 0; i < views.getLength(); i++) {
                Element view = (Element) views.item(i);
                if (view.getAttribute("android:inputType").contains("numberDecimal")) {
                    assertEquals(file.getName() + " " + view.getAttribute("android:id"),
                            "0123456789.,", view.getAttribute("android:digits"));
                }
            }
        }
        try (Stream<Path> sources = Files.walk(new File("src/main/java").toPath())) {
            List<String> own = new ArrayList<>();
            for (Path path : sources.filter(p -> p.toString().endsWith(".java")).collect(Collectors.toList())) {
                if (new String(Files.readAllBytes(path), StandardCharsets.UTF_8).contains("FLAG_DECIMAL")) {
                    own.add(path.getFileName().toString());
                }
            }
            assertEquals("use PageUi.decimal", Collections.singletonList("PageUi.java"), own);
        }
    }

    @Test
    public void pilotExercisesHaveNamedTechniquePhases() throws IOException {
        ExerciseTexts texts = exercises("raw");
        for (String id : PHASED) {
            assertEquals(id, 3, texts.of(id).steps.size());
            assertEquals(id, "Set up", texts.of(id).steps.get(0).label);
        }
        // Exercises without phase data keep their plain cues.
        assertNull(texts.of("db_curl").steps.get(0).label);
    }

    /** The labels of core and the catalog names are English. A screen that shows one cannot be translated. */
    @Test
    public void screensDoNotShowTheEnglishWordsOfCore() throws IOException {
        List<String> found = new ArrayList<>();
        for (String folder : new String[]{"ui", "background"}) {
            try (Stream<Path> files = Files.walk(new File("src/main/java/com/liftlogic/app/" + folder).toPath())) {
                for (Path file : files.filter(path -> path.toString().endsWith(".java")).collect(Collectors.toList())) {
                    String name = file.getFileName().toString();
                    if (name.equals("Labels.java") || name.equals("ExerciseWords.java")) {
                        continue;
                    }
                    int number = 0;
                    for (String line : new String(Files.readAllBytes(file), StandardCharsets.UTF_8).split("\r?\n")) {
                        number++;
                        if (line.replaceAll("\\b(gym|currentGroup|member|profile|p|getProfile\\(\\))\\.getName\\(\\)", "").contains(".getName()")
                                || line.contains(".getLabel()") && !line.contains("rovider")
                                || line.matches(".*(setText|setTitle|setContentDescription|message)\\(\"[^\"]*[A-Za-z]{2}.*")) {
                            found.add(name + ":" + number + " " + line.trim());
                        }
                    }
                }
            }
        }
        assertTrue(String.join("\n", found), found.isEmpty());
    }

    private static <T> List<String> labels(T[] constants, Function<T, String> label) {
        return Arrays.stream(constants).map(label).collect(Collectors.toList());
    }

    private static ExerciseTexts exercises(String folder) throws IOException {
        Path file = new File(RES, folder + "/exercises.json").toPath();
        try (Reader json = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return new ExerciseTexts(json);
        }
    }

    private static List<String> array(String name) throws Exception {
        return texts("values").get("string-array " + name);
    }

    /** All texts of one language: "string app_name" to its words. A word form starts with its quantity. */
    private static Map<String, List<String>> texts(String folder) throws Exception {
        Map<String, List<String>> all = new TreeMap<>();
        for (File file : new File(RES, folder).listFiles()) {
            Document document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file);
            for (String kind : new String[]{"string", "string-array", "plurals"}) {
                NodeList found = document.getElementsByTagName(kind);
                for (int i = 0; i < found.getLength(); i++) {
                    Element text = (Element) found.item(i);
                    if (!"false".equals(text.getAttribute("translatable"))) {
                        all.put(kind + " " + text.getAttribute("name"), words(text));
                    }
                }
            }
        }
        return all;
    }

    private static List<String> words(Element text) {
        NodeList items = text.getElementsByTagName("item");
        if (items.getLength() == 0) {
            return Collections.singletonList(text.getTextContent());
        }
        List<String> words = new ArrayList<>();
        for (int i = 0; i < items.getLength(); i++) {
            Element item = (Element) items.item(i);
            words.add((item.hasAttribute("quantity") ? item.getAttribute("quantity") + ":" : "") + item.getTextContent());
        }
        return words;
    }

    private static Set<String> placeholders(List<String> words) {
        Set<String> found = new TreeSet<>();
        for (String word : words) {
            Matcher matcher = PLACEHOLDER.matcher(word);
            while (matcher.find()) {
                found.add(matcher.group());
            }
        }
        return found;
    }

    private static List<String> quantities(List<String> forms) {
        return forms.stream().map(form -> form.substring(0, form.indexOf(':'))).collect(Collectors.toList());
    }
}
