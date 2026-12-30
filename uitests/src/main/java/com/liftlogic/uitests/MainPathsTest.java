package com.liftlogic.uitests;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.view.accessibility.AccessibilityNodeInfo;

import org.junit.After;
import org.junit.Before;
import org.junit.FixMethodOrder;
import org.junit.Test;
import org.junit.runners.MethodSorters;

import java.util.function.Supplier;

/** The paths a person takes every day, on a clean phone and with a new account each time. */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
public class MainPathsTest {
    /** The first words of the tick of an open row. */
    private static final String NEXT_SET = "Log Set";
    private static final String PASSWORD = "secret12";
    private static int accounts;

    private String email;

    @Before
    public void startClean() {
        Phone.forgetEverything();
        email = newEmail();
    }

    @After
    public void leaveThePhoneOnline() {
        Phone.online(true);
        Phone.kill();
    }

    @Test
    public void aNewPersonGetsAPlanForTheirAnswers() {
        register(email);
        Phone.tapText("Strength");
        Phone.tapText("Mon");
        Phone.tapText("Wed");
        Phone.tapText("Fri");
        Phone.tapId("stepNext");
        Phone.tapText("60 min");
        Phone.byText("Your plan is ready");
        Phone.tapId("stepLater");

        Phone.byId("startWorkout");
        Phone.tapText("Plan");
        Phone.byText("Day 1 · Full body A");
        Phone.byText("Day 2 · Full body B");
        Phone.scrollTo("Day 3 · Full body C");
        assertFalse("three chosen days are a cycle of three", Phone.showsText("Day 4 · Full body D"));
    }

    @Test
    public void aWorkoutIsLoggedFinishedAndFoundInTheHistory() {
        registerWithPlan(email);
        Phone.tapId("startWorkout");
        logSet("42,5", "6");
        Phone.byText("Set 1 is logged, 42.5 kg × 6 reps. Tap to take it back.");

        String first = Phone.textOf("timerText");
        Phone.until("the rest to count down", () -> !first.equals(Phone.textOf("timerText")));
        Phone.tapId("timerSkip");
        Phone.until("the rest to end", () -> !Phone.showsId("timerText"));

        logSet("42.5", "8");
        finish(true);
        Phone.byText("2 sets logged");
        Phone.tapText("View summary");
        Phone.byText("42.5 kg × 6");
        Phone.byText("42.5 kg × 8");
        Phone.byText("595 kg");
    }

    @Test
    public void aWorkoutGoesOnAfterTheAppWasKilled() {
        registerWithPlan(email);
        Phone.tapId("startWorkout");
        logSet("40", "8");
        Phone.kill();

        Phone.open();
        Phone.tapText("Resume workout");
        Phone.byText("Set 1 is logged, 40 kg × 8 reps. Tap to take it back.");
        assertTrue("the rest goes on too", Phone.showsId("timerText"));
        logSet("40", "8");
        finish(true);
        Phone.byText("2 sets logged");
    }

    @Test
    public void aWorkoutWithoutTheInternetReachesTheAccount() {
        registerWithPlan(email);
        Phone.online(false);
        Phone.tapId("startWorkout");
        logSet("50", "5");
        finish(true);
        Phone.byText("1 set logged");
        Phone.kill();
        Phone.open();
        Phone.byText("1 set logged");

        Phone.online(true);
        waitForTheAccount();
        // A clean phone knows only what the account has.
        Phone.forgetEverything();
        signIn(email);
        Phone.byText("1 of 1 workouts");
    }

    @Test
    public void aChangedPlanKeepsTheProgression() {
        registerWithPlan(email);
        Phone.tapId("startWorkout");
        for (int i = 0; i < 3; i++) {
            logSet("40", "10");
        }
        finish(true);

        Phone.tapText("Plan");
        Phone.tapText("Day 1 · Full body");
        Phone.tapText("Barbell Squat");
        // The first plus belongs to the sets.
        Phone.tapId("stepPlus");
        Phone.byText("4 sets, 6 to 10 reps");
        Phone.back();

        Phone.tapText("Today");
        Phone.tapText("Start another workout");
        Phone.byText("Which workout today?");
        Phone.tapText("Day 1 · Full body");
        Phone.byText("Log Set 1, 42.5 kg × 6 reps");
        assertEquals("the plan has one more set now", 4, Phone.count("setDone"));
    }

    @Test
    public void anotherPersonDoesNotSeeTheDataOfTheFirst() {
        registerWithPlan(email);
        Phone.tapId("startWorkout");
        logSet("60", "5");
        finish(true);
        waitForTheAccount();
        signOut();

        Phone.tapId("register");
        registerWithPlanHere(newEmail());
        Phone.byText("0 of 1 workouts");
        assertFalse(Phone.showsText("1 set logged"));
        signOut();

        fillSignIn(email);
        Phone.byText("1 of 1 workouts");
    }

    @Test
    public void theLanguageChangesInsideTheAccountWindow() {
        registerWithPlan(email);
        chooseLanguage("Language", "Русский", "Аккаунт", "План");
        chooseLanguage("Язык", "עברית", "חשבון", "תוכנית");
        chooseLanguage("שפה", "English", "Account", "Plan");
    }

    @Test
    public void aNoteStaysWithTheExercise() {
        registerWithPlan(email);
        Phone.tapId("startWorkout");
        Phone.tapId("exerciseMore");
        Phone.tapText("Add a note");
        Phone.type("input", "RackOn6");
        Phone.tapId("button1");
        Phone.byText("RackOn6");
        logSet("40", "8");
        finish(true);

        Phone.tapText("Start another workout");
        Phone.tapText("Day 1 · Full body");
        Phone.byText("RackOn6");
    }

    @Test
    public void aShortWorkoutStaysShortAfterTheAppWasKilled() {
        registerWithPlan(email);
        Phone.tapId("startWorkout");
        Phone.byId("setDone");
        int whole = Phone.count("setDone");
        // An empty workout is gone when the user leaves it.
        Phone.back();

        Phone.tapText("Less time today");
        Phone.byText("How much time today?");
        Phone.tap(() -> Phone.byId("rowTitle"));
        String line = Phone.textOf("shortNotice");
        int sets = Phone.count("setDone");
        assertTrue(line, line.startsWith("Short version, "));
        assertTrue(sets + " sets instead of " + whole, sets > 0 && sets <= whole);
        Phone.kill();

        Phone.open();
        Phone.tapText("Resume workout");
        Phone.byText(line);
        assertEquals("the targets of the short day stay", sets, Phone.count("setDone"));
        logSet("40", "8");
        finish(true);
        Phone.tapText("View summary");
        Phone.until("the mark of a short workout", () -> Phone.showsPart(" · Short"));
    }

    @Test
    public void aPauseWaitsAndCanBeEnded() {
        registerWithPlan(email);
        Phone.tapText("Choose another day");
        Phone.tapText("Pause the plan");
        // The dates start with a week from today.
        Phone.tapId("confirm_button");
        Phone.byText("Train anyway");
        assertTrue(Phone.showsText("End the pause"));
        Phone.kill();

        Phone.open();
        Phone.tapText("End the pause");
        // Only the usual card has this line. "Train anyway" is on a day of rest too, and the plan has one day a week.
        Phone.byText("Choose another day");
        assertFalse("the pause is over", Phone.showsText("End the pause"));
    }

    /**
     * Changes the language in the window of the account. The window comes back in the new language, its cross
     * closes it, and the page under it answers to real touches: an invisible layer over the screen would take them.
     */
    private static void chooseLanguage(String row, String language, String account, String plan) {
        Phone.touch(() -> Phone.byId("headerAvatar"));
        Phone.byId("zoomTitle");
        Phone.tap(() -> Phone.scrollTo(row));
        // The list takes no touch while it slides in, about half a second.
        Phone.tapText(language);
        Phone.until("the window in " + language, () -> Phone.showsId("zoomTitle")
                && account.equals(Phone.textOf("zoomTitle")));
        Phone.touch(() -> Phone.byId("zoomClose"));
        Phone.until("the window to close", () -> !Phone.showsId("zoomTitle"));
        Phone.touch(() -> Phone.byText(plan));
        Phone.until("the tab " + plan, () -> plan.equals(Phone.textOf("headerTitle")));
    }

    private static String newEmail() {
        accounts++;
        return "ui" + System.currentTimeMillis() + "-" + accounts + "@example.test";
    }

    private static void register(String email) {
        openTheFirstScreen("create");
        registerHere(email);
    }

    private static void registerHere(String email) {
        Phone.type("name", "Tester");
        Phone.type("email", email);
        Phone.type("password", PASSWORD);
        Phone.hideKeyboard();
        Phone.tapId("create");
        Phone.byText("What is your goal?");
    }

    private static void registerWithPlan(String email) {
        openTheFirstScreen("create");
        registerWithPlanHere(email);
    }

    private static void registerWithPlanHere(String email) {
        registerHere(email);
        Phone.tapText("Muscle gain");
        Phone.tapText("Mon");
        Phone.tapId("stepNext");
        Phone.tapText("60 min");
        Phone.byText("Your plan is ready");
        Phone.tapId("stepLater");
        Phone.byId("startWorkout");
    }

    private static void signIn(String email) {
        openTheFirstScreen("toLogin");
        Phone.tapId("toLogin");
        fillSignIn(email);
    }

    private static void fillSignIn(String email) {
        Phone.type("email", email);
        Phone.type("password", PASSWORD);
        Phone.hideKeyboard();
        Phone.tapId("login");
        Phone.byId("weekSummary");
    }

    private static void openTheFirstScreen(String button) {
        Phone.open();
        Phone.byId(button);
    }

    /** Types both numbers into the next open row and ticks it. The numbers open with one tap and take keys after two. */
    private static void logSet(String weight, String reps) {
        typeInNextSet(0, weight);
        typeInNextSet(1, reps);
        String logged = Phone.label(NEXT_SET);
        Phone.tap(() -> Phone.inRowOf(NEXT_SET, "setDone", 0));
        // The list is drawn again a moment later; until then the old row still looks like the next one.
        Phone.until("the next set after " + logged, () -> !logged.equals(Phone.label(NEXT_SET)));
    }

    private static void typeInNextSet(int place, String number) {
        Supplier<AccessibilityNodeInfo> cell = () -> Phone.inRowOf(NEXT_SET, "cellValue", place);
        boolean known = !cell.get().isShowingHintText();
        Phone.tap(cell);
        // An unknown weight is typed at once, a known number gets minus and plus first.
        if (known) {
            Phone.tap(cell);
        }
        Phone.type(cell, number);
    }

    /** @param asks true when sets of the plan are left, so the app asks first */
    private static void finish(boolean asks) {
        Phone.tap(() -> Phone.scrollTo("Finish"));
        if (asks) {
            Phone.tapId("button1");
        }
        Phone.byText("How hard was it?");
        Phone.tapId("pageAction");
        Phone.byText("Completed today");
    }

    private static void signOut() {
        Phone.tapId("headerAvatar");
        Phone.tap(() -> Phone.scrollTo("Sign out"));
        Phone.tapId("button1");
        Phone.byId("login");
    }

    /** The app itself says when nothing waits on this phone any more. */
    private static void waitForTheAccount() {
        Phone.tapId("headerAvatar");
        Phone.tapText("Your data");
        Phone.byText("Everything is saved in your account.");
        Phone.backTo("headerAvatar");
    }
}
