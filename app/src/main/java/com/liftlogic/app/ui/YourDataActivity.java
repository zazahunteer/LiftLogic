package com.liftlogic.app.ui;

import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FirebaseAuthException;
import com.liftlogic.app.R;
import com.liftlogic.app.data.AccountData;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.CrashReports;
import com.liftlogic.app.data.DataCallback;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.function.IntConsumer;

/** What the account holds: is it saved, a copy for the user, and the deletion of everything. */
public class YourDataActivity extends BaseActivity {
    private static final long CHECK_EVERY_MILLIS = 1500;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable check = this::checkSaved;
    private final ActivityResultLauncher<String> table = registerForActivityResult(
            new ActivityResultContracts.CreateDocument("text/csv"), uri -> export(uri, true));
    private final ActivityResultLauncher<String> everything = registerForActivityResult(
            new ActivityResultContracts.CreateDocument("application/json"), uri -> export(uri, false));

    private final WeeklyCopy weekly = new WeeklyCopy(this);
    private TextView saved;
    /** How the last download went. It stays on the page, a file can take a while. */
    private TextView copied;
    private boolean sent;
    private boolean visible;
    private boolean deleting;
    private GoogleAuthFlow google;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!requireData()) {
            return;
        }
        setContentView(R.layout.activity_page);
        setUpToolbar(R.string.data_title, true);
        padBottom(R.id.pageScroll);
        LinearLayout content = findViewById(R.id.pageContent);

        Rows.section(content, getString(R.string.data_saved_title));
        saved = PageUi.text(this, getString(R.string.data_saved_sending), R.style.Text_Secondary);
        saved.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        content.addView(saved);

        weekly.addTo(content);

        Rows.section(content, getString(R.string.data_copy_title));
        LinearLayout files = Rows.group(content);
        Rows.add(files, 0, getString(R.string.data_sets), getString(R.string.data_sets_detail), null,
                () -> table.launch("liftlogic-workouts-" + LocalDate.now() + ".csv"));
        Rows.add(files, 0, getString(R.string.data_all), getString(R.string.data_all_detail), null,
                () -> everything.launch("liftlogic-" + LocalDate.now() + ".json"));
        copied = PageUi.text(this, "", R.style.Text_Body);
        copied.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        copied.setVisibility(View.GONE);
        content.addView(copied);
        content.addView(PageUi.text(this, getString(R.string.data_copy_note), R.style.Text_Secondary));

        Rows.section(content, getString(R.string.import_section));
        Rows.add(Rows.group(content), 0, getString(R.string.import_title), getString(R.string.import_row), null,
                () -> startActivity(new Intent(this, ImportActivity.class)));

        addCrashReports(content);

        MaterialButton delete = addDeletion(content);
        google = new GoogleAuthFlow(this, new GoogleAuthFlow.Ui() {
            @Override
            public void busy(boolean value) {
                delete.setEnabled(!value);
            }

            @Override
            public void notice(int message) {
                showMessage(message);
            }
        });
    }

    private void addCrashReports(LinearLayout content) {
        if (CrashReports.isAvailable(this)) {
            Rows.section(content, getString(R.string.crash_title));
            SwitchRow.add(Rows.group(content), getString(R.string.crash_switch), getString(R.string.crash_note),
                    CrashReports.isOn(), on -> CrashReports.turn(this, on));
        }
    }

    private MaterialButton addDeletion(LinearLayout content) {
        Rows.section(content, getString(R.string.data_delete));
        content.addView(PageUi.text(this, getString(R.string.data_delete_detail), R.style.Text_Secondary));
        MaterialButton delete = PageUi.action(this, getString(R.string.data_delete), false, this::askToDelete);
        delete.setTextColor(getColor(R.color.danger));
        delete.setStrokeColor(ColorStateList.valueOf(getColor(R.color.danger)));
        content.addView(delete);
        return delete;
    }

    @Override
    protected void onStart() {
        super.onStart();
        visible = true;
        if (saved != null) {
            AccountData.whenSent(() -> sent = true);
            weekly.refresh();
            checkSaved();
        }
    }

    @Override
    protected void onStop() {
        visible = false;
        handler.removeCallbacks(check);
        super.onStop();
    }

    private void checkSaved() {
        if (!visible || deleting) {
            return;
        }
        boolean all = sent && AccountData.workoutsWaiting() == 0;
        int text = isOnline() ? all ? R.string.data_saved_all : R.string.data_saved_sending
                : all ? R.string.data_saved_offline : R.string.data_saved_waiting;
        if (!getString(text).contentEquals(saved.getText())) {
            saved.setText(text);
        }
        handler.postDelayed(check, CHECK_EVERY_MILLIS);
    }

    private void export(Uri file, boolean setsOnly) {
        if (file == null || copied == null) {
            return;
        }
        tell(R.string.data_copy_working);
        DataCallback<AccountData.Export> write = new DataCallback<AccountData.Export>() {
            @Override
            public void onSuccess(AccountData.Export copy) {
                // "wt" also shortens a longer file that the user chose to replace.
                try (OutputStream out = getContentResolver().openOutputStream(file, "wt")) {
                    out.write(copy.text.getBytes(StandardCharsets.UTF_8));
                } catch (Exception notWritten) {
                    onError(notWritten);
                    return;
                }
                tell(copy.onlyFromPhone ? R.string.data_copy_partial : R.string.data_copy_done);
            }

            @Override
            public void onError(Exception error) {
                tell(R.string.data_copy_failed);
            }
        };
        if (setsOnly) {
            AccountData.setsTable(isOnline(), write);
        } else {
            AccountData.everything(isOnline(), write);
        }
    }

    private void tell(int message) {
        copied.setVisibility(View.VISIBLE);
        copied.setText(message);
    }

    private void askToDelete() {
        if (!isOnline()) {
            showMessage(R.string.data_delete_offline);
            return;
        }
        boolean password = AccountData.hasPassword();
        new MaterialAlertDialogBuilder(this).setTitle(R.string.data_delete_question)
                .setMessage(getString(R.string.data_delete_detail)
                        + (weekly.hasFolder() ? "\n\n" + getString(R.string.backup_delete_note) : "")
                        + (password ? "" : "\n\n" + getString(R.string.data_delete_google)))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.data_delete_continue, (dialog, which) -> {
                    if (password) {
                        askPassword();
                    } else {
                        google.confirm(credential -> confirm(credential, null));
                    }
                }).show();
    }

    private void askPassword() {
        View view = getLayoutInflater().inflate(R.layout.dialog_text_input, null);
        TextInputLayout layout = FieldErrors.clearing(view.findViewById(R.id.inputLayout));
        TextInputEditText input = view.findViewById(R.id.input);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        layout.setHint(getString(R.string.data_delete_password));
        layout.setEndIconMode(TextInputLayout.END_ICON_PASSWORD_TOGGLE);
        // The error mark would take the place of the button that shows the password.
        layout.setErrorIconDrawable(null);
        AlertDialog dialog = new MaterialAlertDialogBuilder(this).setTitle(R.string.data_delete_question)
                .setView(view).setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.data_delete_final, null).create();
        dialog.setOnShowListener(shown -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
            String password = String.valueOf(input.getText());
            if (password.isEmpty()) {
                layout.setError(getString(R.string.data_delete_wrong));
                return;
            }
            button.setEnabled(false);
            confirm(AccountData.password(password), message -> {
                if (message == 0) {
                    dialog.dismiss();
                } else {
                    button.setEnabled(true);
                    layout.setError(getString(message));
                }
            });
        }));
        dialog.show();
    }

    /** @param result gets 0 or the text of the problem; null shows the problem on the page */
    private void confirm(AuthCredential credential, IntConsumer result) {
        AccountData.confirmOwner(credential, new DataCallback<Void>() {
            @Override
            public void onSuccess(Void ignored) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (result != null) {
                    result.accept(0);
                }
                delete();
            }

            @Override
            public void onError(Exception error) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                int message = result != null && error instanceof FirebaseAuthException
                        ? R.string.data_delete_wrong : ErrorMessages.forAuth(error);
                if (result != null) {
                    result.accept(message);
                } else {
                    showMessage(message);
                }
            }
        });
    }

    private void delete() {
        deleting = true;
        // A new copy of this screen would load the account again while it is being deleted.
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LOCKED);
        stopBackgroundWork();
        AlertDialog working = new MaterialAlertDialogBuilder(this)
                .setMessage(R.string.data_delete_working).setCancelable(false).show();
        AccountData.delete(this, new DataCallback<Void>() {
            @Override
            public void onSuccess(Void ignored) {
                leave(R.string.data_delete_done);
            }

            @Override
            public void onError(Exception error) {
                AppData.get().auth().logout();
                leave(R.string.data_delete_failed);
            }

            private void leave(int message) {
                if (!isDestroyed()) {
                    working.dismiss();
                }
                Toast.makeText(getApplicationContext(), message, Toast.LENGTH_LONG).show();
                openSignIn();
                // The screens below still show the deleted account.
                finishAffinity();
            }
        });
    }
}
