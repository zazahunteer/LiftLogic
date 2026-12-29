package com.liftlogic.app;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Status of the roadmap (LIFTLOGIC_IDEAL_PROMPT.md), part 2: is it connected?
 * These tests read the source files. They find a method that exists but is never called,
 * a missing file or a wrong setting. Red means "not done yet".
 * Green here is not a proof that it works on a phone: that needs a run on a device.
 */
public class RoadmapWiringTest {

    private static String read(String path) {
        File base = new File(System.getProperty("liftlogic.root", "."));
        for (File folder : new File[]{base, new File(base, "..")}) {
            File file = new File(folder, path);
            if (file.isFile()) {
                return text(file.toPath());
            }
        }
        return "";
    }

    private static String text(Path path) {
        try {
            return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
        } catch (IOException unreadable) {
            return "";
        }
    }

    private static File folder(String path) {
        File base = new File(System.getProperty("liftlogic.root", "."));
        File first = new File(base, path);
        return first.exists() ? first : new File(new File(base, ".."), path);
    }

    private static List<Path> javaFiles() {
        try (Stream<Path> files = Files.walk(folder("app/src/main/java").toPath())) {
            return files.filter(file -> file.toString().endsWith(".java")).collect(Collectors.toList());
        } catch (IOException missing) {
            return new ArrayList<>();
        }
    }

    /** All code without comments, so a comment never counts as a call. */
    private static String code() {
        StringBuilder all = new StringBuilder();
        for (Path file : javaFiles()) {
            all.append(text(file).replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("(?m)//.*$", "")).append('\n');
        }
        return all.toString();
    }

    private static int count(String regex, String text) {
        Matcher matcher = Pattern.compile(regex).matcher(text);
        int found = 0;
        while (matcher.find()) {
            found++;
        }
        return found;
    }

    private static String source(String name) {
        for (Path file : javaFiles()) {
            if (file.getFileName().toString().equals(name + ".java")) {
                return text(file);
            }
        }
        return "";
    }

    @Test
    public void s0_theProjectWasFound() {
        assertTrue("source folder not found from " + new File(".").getAbsolutePath(), javaFiles().size() > 50);
    }

    @Test
    public void s1_4_theAppAsksHowHardTheWorkoutWas() {
        assertTrue("setSessionRpe is never called", count("\\.setSessionRpe\\(", code()) > 0);
    }

    @Test
    public void s1_5_notificationPermissionIsRequested() {
        String all = code();
        // One launch and at least one call of the method that contains it, besides its declaration.
        assertTrue("askForNotifications exists but nobody calls it",
                all.contains("POST_NOTIFICATIONS") && (count("askForNotifications\\(", all) > 1
                        || !all.contains("void askForNotifications(")));
    }

    @Test
    public void s1_6_theVoiceIsNotCutAtTheEndOfRest() {
        String service = source("RestTimerService");
        assertTrue("speak() is followed by an immediate stop",
                service.contains("UtteranceProgressListener") || count("STOP_DELAY_MILLIS", service) > 1);
    }

    @Test
    public void s1_6_restEndsOnTimeWithTheScreenOff() {
        String service = source("RestTimerService");
        assertTrue("only Handler.postDelayed", service.contains("WakeLock") || service.contains("AlarmManager"));
    }

    @Test
    public void s1_7_theDailyCheckIsScheduled() {
        assertTrue("DailyCheckWorker.schedule is never called",
                count("DailyCheckWorker\\.schedule\\(", code()) > 0);
    }

    @Test
    public void s1_8_appCheckIsConnected() {
        assertTrue(read("app/build.gradle.kts").contains("firebase-appcheck"));
    }

    @Test
    public void s2_04_editingADayDoesNotLockThePlan() {
        String screens = source("PlanDayActivity") + source("PlanDayList") + source("PlanLineEditor")
                + source("PlanSettingsActivity") + source("WeekReviewActivity");
        assertFalse(screens.contains("CUSTOM_LOCKED"));
        assertTrue("an edit does not go through the plan store", screens.contains(".saveEdit("));
    }

    /** The screen asks PlanStore.loadRevisions, which asks the repository, so loadPlanRevisions has one caller. */
    @Test
    public void s2_05_oldPlansCanBeOpened() {
        assertTrue(count("\\.loadPlanRevisions\\(", source("PlanStore")) > 0);
        assertTrue("the older plans have no screen", source("PlanHistoryActivity").contains(".loadRevisions("));
        assertTrue("nothing opens the screen", source("PlanSettingsActivity").contains("PlanHistoryActivity.intent("));
    }

    /** The choices of a set offer the types in SetTypePicker and hand the chosen one to SetSaver as a variable. */
    @Test
    public void s2_07_warmUpSetsCanBeLogged() {
        assertTrue("the sheet does not offer a warm-up set",
                Pattern.compile("TYPES = \\{[^}]*TYPE_WARMUP[^}]*TYPE_DROP").matcher(source("SetTypePicker")).find());
        assertTrue("a set has no choice of the type", source("SetOptions").contains("new SetTypePicker("));
        assertTrue("a new set does not get its type", source("SetSaver").contains("set.setType(type)"));
        assertTrue("an edited set does not get its type", source("SetSaver").contains("edited.setType(type)"));
        assertTrue("the tick forgets the type", source("SetTable").contains("draft.getType()"));
    }

    @Test
    public void s2_12_oneStartOfTheWeek() {
        String data = source("AppData");
        assertFalse("the group counts from Monday, other screens from the phone's setting",
                data.contains("DayOfWeek.MONDAY") && code().contains("getFirstDayOfWeek"));
    }

    /**
     * Only the first profile of an account is written as a whole. createProfile is called after the server
     * said that there is no profile, so there is nothing it could overwrite.
     */
    @Test
    public void s3_1_theProfileIsNotOverwrittenAsAWhole() {
        String repository = source("UserRepository");
        int create = repository.indexOf("void createProfile(");
        int next = repository.indexOf("\n    }", create);
        assertTrue("createProfile was not found", create >= 0 && next > create);
        String others = repository.substring(0, create) + repository.substring(next);
        assertFalse(others.contains("userDocument.set(profile)"));
        assertTrue(others.contains("userDocument.set(profile, SetOptions.mergeFields("));
    }

    @Test
    public void s3_1_theDayIsNotOverwrittenAsAWhole() {
        assertFalse(Pattern.compile("getEpochDay\\(\\)\\)\\)\\.set\\(day\\)").matcher(source("DayLogRepository")).find());
    }

    @Test
    public void s3_6_dataCanBeExported() {
        assertTrue(code().contains("ACTION_CREATE_DOCUMENT") || code().contains("CreateDocument"));
    }

    @Test
    public void s3_6_theAccountCanBeDeleted() {
        assertTrue(count("deleteAccount|getCurrentUser\\(\\)\\.delete\\(\\)|user\\.delete\\(\\)", code()) > 0);
    }

    @Test
    public void s4_1_onlyMembersReadAGroup() {
        String rules = read("firestore.rules");
        int groups = rules.indexOf("match /groups/");
        assertTrue("rules not found", groups >= 0);
        assertFalse("any signed-in user reads every group",
                rules.substring(groups).matches("(?s).*allow read[^;]*: if request\\.auth != null;.*"));
    }

    @Test
    public void s4_3_theRulesHaveTests() {
        assertTrue(folder("firebase.json").isFile());
    }

    @Test
    public void s5_2_noScreenIsLongerThan800Lines() {
        List<String> large = new ArrayList<>();
        for (Path file : javaFiles()) {
            int lines = count("\n", text(file));
            if (lines > 800) {
                large.add(file.getFileName() + " " + lines);
            }
        }
        assertTrue(large.toString(), large.isEmpty());
    }

    @Test
    public void s5_1_noLineIsLongerThan200Characters() {
        int found = 0;
        for (Path file : javaFiles()) {
            for (String line : text(file).split("\n")) {
                found += line.length() > 200 ? 1 : 0;
            }
        }
        assertTrue(found + " lines are longer than 200 characters", found == 0);
    }

    @Test
    public void s5_3_deadClassesAreGone() {
        assertTrue(source("StageLineView").isEmpty() && source("ProviderRegistry").isEmpty());
    }

    /** The caches of Python stay on the computer: git ignores them. */
    @Test
    public void s5_8_theRepositoryHasNoQaFolders() throws IOException {
        List<Path> found = new ArrayList<>();
        for (String name : new String[]{"delivery", ".qa"}) {
            if (folder(name).isDirectory()) {
                try (Stream<Path> files = Files.walk(folder(name).toPath())) {
                    files.filter(Files::isRegularFile).filter(file -> !file.toString().contains("__pycache__"))
                            .forEach(found::add);
                }
            }
        }
        assertTrue(found.toString(), found.isEmpty());
    }

    @Test
    public void s6_11_thereIsATranslation() {
        assertTrue(folder("app/src/main/res/values-iw").isDirectory()
                || folder("app/src/main/res/values-ru").isDirectory());
    }

    /** They are a module of their own (uitests), because they also run on the shrunk build. */
    @Test
    public void s8_1_thereAreScreenTests() {
        String paths = read("uitests/src/main/java/com/liftlogic/uitests/MainPathsTest.java");
        assertTrue("the six main paths have no tests", count("@Test", paths) >= 6);
    }

    @Test
    public void s8_2_testsRunOnGitHub() {
        assertTrue(folder(".github/workflows").isDirectory());
    }

    @Test
    public void s8_3_targetSdkIsUpToDate() {
        Matcher matcher = Pattern.compile("targetSdk\\s*=\\s*(\\d+)").matcher(read("app/build.gradle.kts"));
        assertTrue("targetSdk not found", matcher.find());
        assertTrue("targetSdk is " + matcher.group(1), Integer.parseInt(matcher.group(1)) >= 36);
    }

    @Test
    public void s8_4_theReleaseBuildIsShrunk() {
        assertTrue(Pattern.compile("isMinifyEnabled\\s*=\\s*true").matcher(read("app/build.gradle.kts")).find());
    }

    /** The first version looked for one exact text and was green while the limit was still there. */
    @Test
    public void s2_16_recordsStillWorkAfter300Workouts() {
        String data = source("AppData");
        int start = data.indexOf("boolean historyMayBeIncomplete()");
        assertTrue("historyMayBeIncomplete was not found", start >= 0);
        String body = data.substring(start, data.indexOf("\n    }", start));
        assertFalse("from the 300th workout on the app never shows a new record", body.contains("workouts.size()"));
        assertTrue("nothing brings the older workouts", source("DataSync").contains("WorkoutRefresh.older("));
    }

    @Test
    public void s8_4_theReleaseRulesKeepEveryStoredClass() {
        String rules = read("app/proguard-rules.pro");
        List<String> missing = new ArrayList<>();
        for (String name : new String[]{"DayLog", "PlanRevision", "CheckIn", "NutritionDay", "RestClock"}) {
            if (!rules.contains(name) && !rules.contains("com.liftlogic.app.**")) {
                missing.add(name);
            }
        }
        assertTrue("a release build would not read these from storage: " + missing, missing.isEmpty());
    }
}
