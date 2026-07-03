package com.liftlogic.app.ui;

import android.os.Bundle;

import com.liftlogic.app.R;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.ProgressFilters;

/** Sets and total weight of every week or month, and the muscles behind the chosen bar. */
public final class VolumeActivity extends BaseActivity {
    private VolumePanel panel;
    /** Older workouts may arrive while the page is open. */
    private final Runnable historyChanged = this::render;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!requireData()) {
            return;
        }
        setContentView(R.layout.activity_volume);
        setUpToolbar(R.string.volume_all_weeks, true);
        padBottom(R.id.pageScroll);
        panel = new VolumePanel(this, findViewById(R.id.pageScroll), new ProgressFilters(this));
    }

    @Override
    protected void onStart() {
        super.onStart();
        AppData.get().observe(historyChanged);
    }

    @Override
    protected void onStop() {
        AppData.get().unobserve(historyChanged);
        super.onStop();
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    private void render() {
        if (panel != null) {
            panel.render();
        }
    }
}
