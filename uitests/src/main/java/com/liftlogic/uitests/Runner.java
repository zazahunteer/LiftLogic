package com.liftlogic.uitests;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Bundle;

import org.junit.runner.Description;
import org.junit.runner.JUnitCore;
import org.junit.runner.Request;
import org.junit.runner.Result;
import org.junit.runner.notification.Failure;
import org.junit.runner.notification.RunListener;

import java.util.Locale;

/**
 * Runs the JUnit tests on the phone and reports them in the form Gradle and "am instrument" read.
 * The usual runner is a library; this is the small part of it the project needs.
 *
 * One test: adb shell am instrument -w -e class com.liftlogic.uitests.MainPathsTest#name
 * com.liftlogic.uitests/.Runner
 */
public class Runner extends Instrumentation {
    private static final int STARTED = 1;
    private static final int PASSED = 0;
    private static final int FAILED = -2;

    private String wanted;
    private String watch;
    private String calendar;

    @Override
    public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        wanted = arguments.getString("class");
        watch = arguments.getString("watch");
        calendar = arguments.getString("calendar");
        start();
    }

    @Override
    public void onStart() {
        if (watch != null || calendar != null) {
            Bundle said = new Bundle();
            said.putString(REPORT_KEY_STREAMRESULT, watch != null ? new Watch(getContext()).run(watch)
                    : FakeCalendar.turn(getContext(), "on".equals(calendar)));
            finish(Activity.RESULT_OK, said);
            return;
        }
        Phone.attach(this);
        Request request = Request.aClass(MainPathsTest.class);
        if (wanted != null && wanted.contains("#")) {
            request = Request.method(MainPathsTest.class, wanted.substring(wanted.indexOf('#') + 1));
        }
        JUnitCore junit = new JUnitCore();
        junit.addListener(new Report(request.getRunner().testCount()));
        Result result = junit.run(request);
        Bundle end = new Bundle();
        end.putString(REPORT_KEY_STREAMRESULT, String.format(Locale.US, "%n%s (%d tests, %d failures)%n",
                result.wasSuccessful() ? "OK" : "FAILURES!!!", result.getRunCount(), result.getFailureCount()));
        finish(Activity.RESULT_OK, end);
    }

    private class Report extends RunListener {
        private final int total;
        private int current;
        private Failure failure;

        Report(int total) {
            this.total = total;
        }

        @Override
        public void testStarted(Description test) {
            current++;
            failure = null;
            send(STARTED, test);
        }

        @Override
        public void testFailure(Failure failed) {
            failure = failed;
        }

        @Override
        public void testFinished(Description test) {
            send(failure == null ? PASSED : FAILED, test);
        }

        private void send(int code, Description test) {
            Bundle status = new Bundle();
            status.putString(REPORT_KEY_IDENTIFIER, "Runner");
            status.putInt("numtests", total);
            status.putInt("current", current);
            status.putString("class", test.getClassName());
            status.putString("test", test.getMethodName());
            if (code == FAILED) {
                status.putString("stack", failure.getTrace());
                status.putString(REPORT_KEY_STREAMRESULT, "\n" + test.getMethodName() + ": " + failure.getMessage());
            }
            sendStatus(code, status);
        }
    }
}
