package com.liftlogic.uitests;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.graphics.Rect;
import android.graphics.Region;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * The hands and eyes of the tests: finds what is on the screen, taps it, types, closes the app and
 * switches the internet. It sees the screen the way TalkBack does.
 */
final class Phone {
    static final String APP = "com.liftlogic.app.qa";
    private static final long PATIENCE_MILLIS = 30_000;
    private static final long PAUSE_MILLIS = 200;
    private static final int MAX_SCROLLS = 12;
    private static final int MAX_TYPING = 3;
    private static final int MAX_BACK = 5;
    private static final int BACK_PAUSES = 10;

    private static UiAutomation automation;

    private Phone() {
    }

    static void attach(Instrumentation instrumentation) {
        automation = instrumentation.getUiAutomation();
        AccessibilityServiceInfo info = automation.getServiceInfo();
        info.flags |= AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
                | AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
        automation.setServiceInfo(info);
    }

    /** Like a phone the app was installed on a moment ago. */
    static void forgetEverything() {
        online(true);
        shell("pm clear " + APP);
        shell("cmd locale set-app-locales " + APP + " --locales en-US");
        shell("pm grant " + APP + " android.permission.POST_NOTIFICATIONS");
    }

    static void open() {
        shell("am start -n " + APP + "/com.liftlogic.app.ui.SplashActivity");
    }

    /** The app is gone at once, without a chance to save anything. */
    static void kill() {
        shell("am force-stop " + APP);
    }

    static void online(boolean on) {
        shell("cmd connectivity airplane-mode " + (on ? "disable" : "enable"));
    }

    static AccessibilityNodeInfo byId(String id) {
        return await("the view " + id, hasId(id));
    }

    static AccessibilityNodeInfo byText(String text) {
        return await("the text " + text, hasText(text));
    }

    static String textOf(String id) {
        return String.valueOf(byId(id).getText());
    }

    static boolean showsId(String id) {
        return first(hasId(id)) != null;
    }

    static boolean showsText(String text) {
        return first(hasText(text)) != null;
    }

    /** For a line that also has a date or a number in it. */
    static boolean showsPart(String part) {
        return first(node -> String.valueOf(node.getText()).contains(part)) != null;
    }

    /** Waits until it is true, or fails with everything that was on the screen. */
    static void until(String what, BooleanSupplier condition) {
        long end = SystemClock.uptimeMillis() + PATIENCE_MILLIS;
        while (!condition.getAsBoolean()) {
            if (SystemClock.uptimeMillis() > end) {
                throw new AssertionError("Waited in vain for " + what + ". On the screen: " + screen());
            }
            SystemClock.sleep(PAUSE_MILLIS);
        }
    }

    /** Scrolls down until the text is there. */
    static AccessibilityNodeInfo scrollTo(String text) {
        for (int i = 0; i < MAX_SCROLLS && !showsText(text); i++) {
            AccessibilityNodeInfo list = first(AccessibilityNodeInfo::isScrollable);
            if (list != null) {
                list.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
            }
            SystemClock.sleep(3 * PAUSE_MILLIS);
        }
        return byText(text);
    }

    static void tapId(String id) {
        tap(() -> byId(id));
    }

    static void tapText(String text) {
        tap(() -> byText(text));
    }

    /**
     * Presses the view, or the row or card it is in. A screen that is still filling can drop the view
     * between the look and the tap. Then it is looked for again: its old place may belong to another row.
     */
    static void tap(Supplier<AccessibilityNodeInfo> look) {
        until("the tap", () -> {
            AccessibilityNodeInfo target = look.get();
            while (target != null && !target.isClickable()) {
                target = target.getParent();
            }
            return target != null && target.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        });
        SystemClock.sleep(2 * PAUSE_MILLIS);
    }

    /** A real touch in the middle of the view. Unlike {@link #tap} it fails when something invisible lies on top. */
    static void touch(Supplier<AccessibilityNodeInfo> look) {
        Rect place = new Rect();
        Rect before = new Rect();
        until("the view to stand still", () -> {
            before.set(place);
            look.get().getBoundsInScreen(place);
            return place.equals(before);
        });
        shell("input tap " + place.centerX() + " " + place.centerY());
        SystemClock.sleep(2 * PAUSE_MILLIS);
    }

    /**
     * Replaces the text of a field, key by key, so the field can refuse a key. The keyboard loses keys
     * while it moves to another field, so they are typed again; a key the field refuses never comes.
     */
    static void type(String id, String text) {
        // Not by its place: while a sheet slides in, the place is not right yet.
        tapId(id);
        type(() -> byId(id), text);
    }

    /** The same for a field that a tap has already opened. */
    static void type(Supplier<AccessibilityNodeInfo> field, String text) {
        until("the cursor in the field for " + text, () -> field.get().isFocused() && keyboardShown());
        for (int i = 0; i < MAX_TYPING && !holds(field, text); i++) {
            shell("input keycombination KEYCODE_CTRL_LEFT KEYCODE_A");
            shell("input text " + text);
            for (int wait = 0; wait < 10 && !holds(field, text); wait++) {
                SystemClock.sleep(PAUSE_MILLIS);
            }
        }
        until("\"" + text + "\" in its field", () -> holds(field, text));
    }

    /** The whole spoken label of the first button with these first words, or "" without one. */
    static String label(String start) {
        AccessibilityNodeInfo button = first(node -> plain(node.getContentDescription()).startsWith(start));
        return button == null ? "" : plain(button.getContentDescription());
    }

    /**
     * The view of a list row that also has a button with these first words.
     * @param index 0 for the first view with this id in the row
     */
    static AccessibilityNodeInfo inRowOf(String button, String id, int index) {
        AccessibilityNodeInfo row = await("the row of " + button,
                node -> plain(node.getContentDescription()).startsWith(button)).getParent();
        List<AccessibilityNodeInfo> all = new ArrayList<>();
        collect(row, all);
        all.removeIf(hasId(id).negate());
        return index < all.size() ? all.get(index) : null;
    }

    static int count(String id) {
        List<AccessibilityNodeInfo> all = nodes();
        all.removeIf(hasId(id).negate());
        return all.size();
    }

    /** Of a password only the number of letters can be seen. */
    private static boolean holds(Supplier<AccessibilityNodeInfo> look, String text) {
        AccessibilityNodeInfo field = look.get();
        CharSequence now = field.getText() == null || field.isShowingHintText() ? "" : field.getText();
        return field.isPassword() ? now.length() == text.length() : text.contentEquals(now);
    }

    /**
     * With a hardware keyboard, which every emulator has, only a small round button is on the screen.
     * It covers nothing and leaves Back to the app, which would close the screen.
     */
    static void hideKeyboard() {
        if (keyboardCovers()) {
            back();
            until("the keyboard to close", () -> !keyboardShown());
        }
    }

    /** Whether the middle of the lower part of the screen belongs to the keyboard. */
    private static boolean keyboardCovers() {
        Region keyboard = new Region();
        Rect app = new Rect();
        for (AccessibilityWindowInfo window : automation.getWindows()) {
            if (window.getType() == AccessibilityWindowInfo.TYPE_INPUT_METHOD) {
                window.getRegionInScreen(keyboard);
            } else if (window.getType() == AccessibilityWindowInfo.TYPE_APPLICATION) {
                window.getBoundsInScreen(app);
            }
        }
        return keyboard.contains(app.centerX(), app.top + app.height() * 5 / 6);
    }

    static void back() {
        shell("input keyevent KEYCODE_BACK");
        SystemClock.sleep(2 * PAUSE_MILLIS);
    }

    /** Closes pages and sheets until the view is there. */
    static void backTo(String id) {
        for (int i = 0; i < MAX_BACK && !showsId(id); i++) {
            back();
            // One Back too many leaves the app, so a slow screen gets its time.
            for (int wait = 0; wait < BACK_PAUSES && !showsId(id); wait++) {
                SystemClock.sleep(PAUSE_MILLIS);
            }
        }
        byId(id);
    }

    private static boolean keyboardShown() {
        for (AccessibilityWindowInfo window : automation.getWindows()) {
            if (window.getType() == AccessibilityWindowInfo.TYPE_INPUT_METHOD) {
                return true;
            }
        }
        return false;
    }

    private static AccessibilityNodeInfo await(String what, Predicate<AccessibilityNodeInfo> wanted) {
        AccessibilityNodeInfo[] found = new AccessibilityNodeInfo[1];
        until(what, () -> {
            found[0] = first(wanted);
            return found[0] != null;
        });
        return found[0];
    }

    private static AccessibilityNodeInfo first(Predicate<AccessibilityNodeInfo> wanted) {
        for (AccessibilityNodeInfo node : nodes()) {
            if (wanted.test(node)) {
                return node;
            }
        }
        return null;
    }

    /** Ids of the app are short here: "logSet". Buttons of a dialog are "button1" and "button2". */
    private static Predicate<AccessibilityNodeInfo> hasId(String id) {
        return node -> {
            String name = node.getViewIdResourceName();
            return name != null && name.endsWith(":id/" + id);
        };
    }

    private static Predicate<AccessibilityNodeInfo> hasText(String text) {
        return node -> plain(node.getText()).equals(text) || plain(node.getContentDescription()).equals(text);
    }

    private static String plain(CharSequence text) {
        return text == null ? "" : text.toString().replace('\u00A0', ' ');
    }

    /** Everything visible in the window that has the focus, or in all windows of the app. */
    private static List<AccessibilityNodeInfo> nodes() {
        List<AccessibilityNodeInfo> all = new ArrayList<>();
        for (AccessibilityWindowInfo window : automation.getWindows()) {
            if (window.getType() == AccessibilityWindowInfo.TYPE_APPLICATION) {
                collect(window.getRoot(), all);
            }
        }
        return all;
    }

    private static void collect(AccessibilityNodeInfo node, List<AccessibilityNodeInfo> all) {
        if (node == null || !node.isVisibleToUser()) {
            return;
        }
        all.add(node);
        for (int i = 0; i < node.getChildCount(); i++) {
            collect(node.getChild(i), all);
        }
    }

    private static String screen() {
        StringBuilder texts = new StringBuilder();
        for (AccessibilityNodeInfo node : nodes()) {
            String text = plain(node.getText()).isEmpty() ? plain(node.getContentDescription()) : plain(node.getText());
            if (!text.isEmpty()) {
                texts.append(" | ").append(text.replace('\n', ' '));
            }
        }
        return texts.toString();
    }

    static String shell(String command) {
        try (InputStream answer = new ParcelFileDescriptor.AutoCloseInputStream(
                automation.executeShellCommand(command))) {
            ByteArrayOutputStream all = new ByteArrayOutputStream();
            byte[] part = new byte[4096];
            int length = answer.read(part);
            while (length > 0) {
                all.write(part, 0, length);
                length = answer.read(part);
            }
            return new String(all.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new AssertionError(command + ": " + e.getMessage(), e);
        }
    }
}
