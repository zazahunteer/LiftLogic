package com.liftlogic.app.ui;

import android.os.Bundle;
import android.widget.TextView;

import com.liftlogic.app.R;

/** Debug-only rendering harness. Does not sign out, change accounts or write data. */
public class DesignPreviewActivity extends BaseActivity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        boolean registration = getIntent().getBooleanExtra("registration", false);
        setContentView(registration ? R.layout.activity_register : R.layout.activity_login);
        SystemBars.padScreen(findViewById(R.id.scroll));
        GoogleAuthFlow flow = new GoogleAuthFlow(this, new GoogleAuthFlow.Ui() {
            public void busy(boolean value) {
                findViewById(R.id.google).setEnabled(!value);
            }

            public void notice(int message) {
                ((TextView) findViewById(R.id.authNotice)).setText(message);
            }
        });
        findViewById(R.id.google).setOnClickListener(v -> flow.start(false));
    }
}
