package com.liftlogic.app.ui;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import com.liftlogic.app.R;

/**
 * Explains why the app reads health data. Health Connect requires such a
 * screen: the system opens it when the user taps "privacy policy" in the
 * permission dialog.
 */
public class PermissionsRationaleActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SystemBars.enable(this);
        setContentView(R.layout.activity_permissions_rationale);
        SystemBars.padTopAndBottom(findViewById(R.id.scroll));
    }
}
