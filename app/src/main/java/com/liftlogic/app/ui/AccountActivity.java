package com.liftlogic.app.ui;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** The address of the account in old links. It has no page of its own: the account is a window of the main screen. */
public class AccountActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        startActivity(new Intent(this, MainActivity.class).putExtra(AccountWindow.EXTRA_ACCOUNT, true)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        finish();
    }
}
