package com.liftlogic.app.ui;

import android.app.Activity;
import android.os.Bundle;
import android.os.SystemClock;
import android.widget.Button;
import android.widget.LinearLayout;

/**
 * Debug only: a crash and a freeze on purpose, to see what becomes of the report. An emulator waits longer than a
 * phone before it calls a freeze a freeze, so {@code --ei seconds 40} makes it last.
 */
public class CrashTestActivity extends Activity {
    private static final int FREEZE_SECONDS = 10;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        int seconds = getIntent().getIntExtra("seconds", FREEZE_SECONDS);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setFitsSystemWindows(true);
        page.addView(button("Crash", () -> {
            throw new IllegalStateException("users/abc/secret", new RuntimeException("typed by the user"));
        }));
        page.addView(button("Freeze for " + seconds + " seconds", () -> SystemClock.sleep(seconds * 1000L)));
        setContentView(page);
    }

    private Button button(String text, Runnable action) {
        Button button = new Button(this);
        button.setText(text);
        button.setOnClickListener(view -> action.run());
        return button;
    }
}
