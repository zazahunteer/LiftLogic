package com.liftlogic.app.ui;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.liftlogic.app.R;
import com.liftlogic.app.core.health.ConnectionState;
import com.liftlogic.app.core.readiness.ReadinessSnapshot;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.DataCallback;
import com.liftlogic.app.data.health.HealthAccess;
import com.liftlogic.app.data.health.HealthReadResult;
import com.liftlogic.app.data.health.ReadinessLoader;
import com.liftlogic.app.data.health.WatchReader;

/**
 * One source of health data: its state, what really arrived, and the way to connect or disconnect it.
 * A granted permission alone is never shown as "working", and nothing is asked before a tap.
 */
abstract class SourceActivity extends PageActivity {
    private boolean reading;

    /** Opens the page of a source: "watch", "scale" or "food". */
    static Intent of(Activity from, String source) {
        Class<?> page = "scale".equals(source) ? ScaleActivity.class
                : "food".equals(source) ? FoodSourceActivity.class : WatchActivity.class;
        return new Intent(from, page);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        View root = findViewById(R.id.pageRoot);
        if (root != null) {
            root.setBackgroundResource(R.drawable.bg_canvas);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (AppData.get().isLoaded()) {
            read();
        }
    }

    /** Reads the watch and the food now and draws what really came back. */
    void read() {
        if (reading) {
            return;
        }
        reading = HealthAccess.readinessInputsGranted(this);
        WatchReader.findNewestActivity(this, this::done);
        ReadinessLoader.load(getApplicationContext(), new DataCallback<ReadinessSnapshot>() {
            @Override
            public void onSuccess(ReadinessSnapshot result) {
                reading = false;
                done();
            }

            @Override
            public void onError(Exception error) {
                reading = false;
                done();
            }
        });
    }

    private void done() {
        if (!isFinishing()) {
            redraw();
        }
    }

    /** The state in words, read aloud when it changes. */
    final void addState(LinearLayout content, ConnectionState state, long newest) {
        TextView view = PageUi.text(this, ConnectionWords.state(this, state, newest), R.style.Text_Section);
        view.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        content.addView(view);
        if (state == ConnectionState.NEEDS_ANDROID_14) {
            boolean installed = HealthAccess.availability(this) == HealthAccess.Availability.NEEDS_NEWER_ANDROID;
            addNote(content, getString(installed ? R.string.bx_status_needs_android : R.string.bx_status_unavailable));
        }
    }

    /** The last read failed or is still running: said next to the state, with the date of the copy that is shown. */
    final void addReadProblem(LinearLayout content) {
        HealthReadResult result = AppData.get().health().getResult();
        if (reading) {
            addNote(content, getString(R.string.bx_status_reading));
        } else if (AppData.get().health().isFailed()) {
            addNote(content, result != null ? getString(R.string.bx_status_error, Formats.dateTime(result.readAtMillis))
                    : getString(R.string.bx_status_error_none));
        }
    }

    final void addNote(LinearLayout content, String text) {
        content.addView(PageUi.text(this, text, R.style.Text_Secondary));
    }

    /** The last row of a connected source. The workouts and the history stay. */
    final void addDisconnect(LinearLayout content, Runnable disconnect) {
        LinearLayout group = Rows.nextGroup(content);
        Rows.add(group, 0, getString(R.string.conn_disconnect), getString(R.string.conn_disconnect_note), null, () -> {
            disconnect.run();
            Feedback.show(this, Feedback.Kind.SAVED, R.string.conn_disconnected);
            read();
            redraw();
        });
    }
}
