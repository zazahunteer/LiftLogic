package com.liftlogic.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.export.DataReport;

import org.junit.Test;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The release build renames classes and fields. What is saved in the cloud or on the phone is found by the
 * names of its fields, so every class that is read back must be kept in proguard-rules.pro.
 */
public class SavedNamesTest {
    private static final Pattern READ_BACK = Pattern.compile("(?:toObjects?|fromJson)\\(.*?\\b([A-Z]\\w+)(?:\\[])?\\.class\\)");
    private static final Pattern KEPT = Pattern.compile("(?m)^-keep class ([\\w.]+)(\\.\\*\\*)? \\{ \\*; }");

    @Test
    public void everyClassThatIsReadBackKeepsItsNames() throws Exception {
        Map<String, String> read = classesReadBack();
        assertTrue("the search still finds the classes: " + read, read.size() >= 9);

        String rules = new String(Files.readAllBytes(Paths.get("proguard-rules.pro")), StandardCharsets.UTF_8);
        Set<String> saved = new TreeSet<>();
        for (String type : read.values()) {
            addWithParts(Class.forName(type), saved);
        }
        assertTrue("a day has a check-in inside: " + saved, saved.contains("com.liftlogic.app.core.readiness.CheckIn"));
        Set<String> renamed = new TreeSet<>();
        for (String type : saved) {
            if (!isKept(rules, type)) {
                renamed.add(type);
            }
        }
        assertEquals("add these to proguard-rules.pro", Collections.emptySet(), renamed);
    }

    /** The app never reads the numbers of the exported file back, so the search above can not find their class. */
    @Test
    public void theNumbersInTheExportedFileKeepTheirNames() throws Exception {
        String rules = new String(Files.readAllBytes(Paths.get("proguard-rules.pro")), StandardCharsets.UTF_8);
        assertTrue(isKept(rules, DataReport.class.getName()));
    }

    /** The class and every class of the app that its saved fields are made of. */
    private static void addWithParts(Type type, Set<String> saved) {
        if (type instanceof ParameterizedType) {
            for (Type part : ((ParameterizedType) type).getActualTypeArguments()) {
                addWithParts(part, saved);
            }
        }
        if (!(type instanceof Class)) {
            return;
        }
        Class<?> one = (Class<?>) type;
        if (one.isArray()) {
            addWithParts(one.getComponentType(), saved);
        }
        if (!one.getName().startsWith("com.liftlogic.app.") || !saved.add(one.getName())) {
            return;
        }
        for (Field field : one.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers()) && !Modifier.isTransient(field.getModifiers())) {
                addWithParts(field.getGenericType(), saved);
            }
        }
    }

    private static boolean isKept(String rules, String type) {
        Matcher rule = KEPT.matcher(rules);
        while (rule.find()) {
            if (rule.group(2) == null ? type.equals(rule.group(1)) : type.startsWith(rule.group(1) + ".")) {
                return true;
            }
        }
        return false;
    }

    /** Simple name to full name. */
    private static Map<String, String> classesReadBack() throws IOException {
        Path root = Paths.get("src/main/java");
        List<Path> files;
        try (Stream<Path> all = Files.walk(root)) {
            files = all.filter(file -> file.toString().endsWith(".java")).collect(Collectors.toList());
        }
        Map<String, String> known = new TreeMap<>();
        for (Path file : files) {
            String path = root.relativize(file).toString().replace('\\', '.').replace('/', '.');
            String type = path.substring(0, path.length() - ".java".length());
            known.put(type.substring(type.lastIndexOf('.') + 1), type);
        }
        Map<String, String> read = new TreeMap<>();
        for (Path file : files) {
            Matcher call = READ_BACK.matcher(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
            while (call.find()) {
                String name = call.group(1);
                assertTrue("a saved class is a class of its own file: " + name, known.containsKey(name));
                read.put(name, known.get(name));
            }
        }
        return read;
    }
}
