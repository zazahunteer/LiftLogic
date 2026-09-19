package com.liftlogic.app.ui;

import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.liftlogic.app.R;
import com.liftlogic.app.data.AppData;

/** Connections > Google account: the ways to sign in to this account. */
public class SignInMethodsActivity extends PageActivity {
    /** The approved size of the Google mark. */
    private static final int LOGO_DP = 20;

    private GoogleAuthFlow google;
    private View googleRow;

    /** One flow for the whole screen: the page draws itself again when the account chooser of Google closes. */
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        google = new GoogleAuthFlow(this, new GoogleAuthFlow.Ui() {
            @Override
            public void busy(boolean isBusy) {
                googleRow.setEnabled(!isBusy);
            }

            @Override
            public void notice(int message) {
                showMessage(message);
                if (message == R.string.google_linked) {
                    redraw();
                }
            }
        });
    }

    @Override
    int title() {
        return R.string.connections_google;
    }

    @Override
    void draw(LinearLayout content) {
        Rows.section(content, getString(R.string.ux_sign_in_methods));
        LinearLayout group = Rows.group(content);
        boolean linked = AppData.get().auth().isLinked("google.com");
        googleRow = Rows.add(group, R.drawable.ic_google, getString(R.string.ux_google),
                linked ? AppData.get().auth().email() : getString(R.string.google_link_note), state(linked), () -> {
                    if (linked) {
                        showLinked();
                    } else {
                        google.start(true);
                    }
                });
        ImageView logo = googleRow.findViewById(R.id.rowIcon);
        logo.clearColorFilter();
        logo.setImageTintList(null);
        logo.getLayoutParams().width = PageUi.dp(this, LOGO_DP);
        logo.getLayoutParams().height = PageUi.dp(this, LOGO_DP);
        Rows.add(group, 0, getString(R.string.ux_email_password), null,
                state(AppData.get().auth().isLinked("password")), null);
        content.addView(PageUi.text(this, getString(R.string.google_only_sign_in), R.style.Text_Secondary));
    }

    private void showLinked() {
        new MaterialAlertDialogBuilder(this).setTitle(R.string.ux_google_linked)
                .setMessage(AppData.get().auth().email()).setPositiveButton(R.string.ok, null).show();
    }

    private String state(boolean linked) {
        return getString(linked ? R.string.ux_linked : R.string.ux_not_linked);
    }
}
