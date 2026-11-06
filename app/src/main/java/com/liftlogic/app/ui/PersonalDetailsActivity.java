package com.liftlogic.app.ui;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.liftlogic.app.R;
import com.liftlogic.app.core.body.BodyMetric;
import com.liftlogic.app.core.body.BodyUnits;
import com.liftlogic.app.core.body.Measurement;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.DataCallback;
import com.liftlogic.app.data.ProfilePhotoStore;
import com.liftlogic.app.data.body.BodyRepository;

import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import java.util.function.DoubleConsumer;

/** Account > Personal details: who this is, and the numbers the food and recovery estimates need. */
public class PersonalDetailsActivity extends ProfilePage {
    private static final String CHOOSE_PHOTO = "photo";
    private static final int MAX_NAME_LENGTH = 30;
    private static final double LOWEST_HEIGHT_CM = 50;
    private static final double HIGHEST_HEIGHT_CM = 300;
    private static final int FIRST_BIRTH_YEAR = 1900;
    private static final int SHORTEST_SLEEP = 300;
    private static final int LONGEST_SLEEP = 900;
    private static final int HOUR = 60;

    private final ActivityResultLauncher<Void> camera = registerForActivityResult(
            new ActivityResultContracts.TakePicturePreview(), picture -> {
                if (picture != null) {
                    savePhoto(picture, null);
                }
            });
    private final ActivityResultLauncher<String> gallery = registerForActivityResult(
            new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    savePhoto(null, uri);
                }
            });

    /** @param photo asks at once where the new photo comes from */
    static Intent intent(Context context, boolean photo) {
        return new Intent(context, PersonalDetailsActivity.class).putExtra(CHOOSE_PHOTO, photo);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state == null && !isFinishing() && getIntent().getBooleanExtra(CHOOSE_PHOTO, false)) {
            getWindow().getDecorView().post(this::choosePhoto);
        }
    }

    @Override
    int title() {
        return R.string.ux_personal_details;
    }

    @Override
    void draw(LinearLayout content) {
        UserProfile profile = AppData.get().getProfile();
        LinearLayout person = Rows.group(content);
        Rows.add(person, 0, getString(R.string.ux_photo), null, getString(R.string.ux_change_photo), this::choosePhoto);
        Rows.add(person, 0, getString(R.string.ux_name), null, profile.getName(), () -> askName(profile));
        Rows.add(person, 0, getString(R.string.rd_email), profile.getEmail(), null, null);

        LinearLayout body = Rows.nextGroup(content);
        double lengthUnit = BodyText.inches() ? BodyUnits.CM_PER_IN : 1;
        measured(body, R.string.personal_weight, profile.getWeightKg(), WeightUnits.kg(1), WeightUnits.unit(),
                BodyMetric.WEIGHT.min, BodyMetric.WEIGHT.max, kg -> setWeight(profile, kg));
        measured(body, R.string.personal_height, profile.getHeightCm(), lengthUnit,
                AppLanguage.unit(BodyText.inches() ? "in" : "cm"), LOWEST_HEIGHT_CM, HIGHEST_HEIGHT_CM,
                profile::setHeightCm);
        measured(body, R.string.ux_birth_year, profile.getBirthYear(), 1, "", FIRST_BIRTH_YEAR,
                LocalDate.now().getYear(), year -> profile.setBirthYear((int) year));
        measured(body, R.string.ux_sleep_target, profile.getSleepNeedMinutes(), HOUR, getString(R.string.hours_short),
                SHORTEST_SLEEP, LONGEST_SLEEP, minutes -> profile.setSleepNeedMinutes((int) Math.round(minutes)));

        Rows.section(content, getString(R.string.personal_for_food));
        LinearLayout food = Rows.group(content);
        ProfileRows.choice(this, food, R.string.ux_energy_equation, R.string.equation_note, R.array.equation_choices,
                new String[]{"UNSPECIFIED", "PLUS_5", "MINUS_161"}, profile.getEnergyEquation(),
                profile::setEnergyEquation);
        ProfileRows.choice(this, food, R.string.ux_activity_level, 0, R.array.activity_choices,
                new String[]{"SEDENTARY", "LIGHT", "MODERATE", "HIGH"}, profile.getActivityLevel(),
                profile::setActivityLevel);
    }

    /**
     * One number of the profile, shown and asked in the user's unit. A missing number is "Not set",
     * never 0, and a number that was not changed is saved exactly as it was.
     *
     * @param stored  the number in the unit it is stored in, 0 when it is missing
     * @param oneUnit how much of the stored unit is one shown unit
     */
    private void measured(LinearLayout group, int title, double stored, double oneUnit, String unit, double min,
            double max, DoubleConsumer save) {
        String shown = stored <= 0 ? "" : plain(stored / oneUnit);
        String value = stored <= 0 ? getString(R.string.rd_not_set)
                : unit.isEmpty() ? shown : getString(R.string.rd_value_unit, shown, unit);
        String question = unit.isEmpty() ? getString(title) : getString(R.string.name_and_unit, getString(title), unit);
        ProfileRows.number(this, group, getString(title), value, question, shown, min / oneUnit, max / oneUnit,
                number -> save.accept(plain(number).equals(shown) ? stored : number * oneUnit));
    }

    private static String plain(double number) {
        return Formats.weight(Math.round(number * 10) / 10.0);
    }

    private void askName(UserProfile profile) {
        EditText name = new EditText(this);
        name.setText(profile.getName());
        new MaterialAlertDialogBuilder(this).setTitle(R.string.ux_name).setView(PageUi.inDialog(name))
                .setNegativeButton(R.string.cancel, null).setPositiveButton(R.string.save, (dialog, which) -> {
                    String value = name.getText().toString().trim();
                    if (!value.isEmpty() && value.length() <= MAX_NAME_LENGTH) {
                        profile.setName(value);
                        AppData.get().saveProfile();
                        redraw();
                    }
                }).show();
    }

    /** The weight of the profile is also a measurement of today. */
    private void setWeight(UserProfile profile, double kg) {
        long now = System.currentTimeMillis();
        profile.setWeightKg(kg);
        profile.setWeightUpdatedAt(now);
        BodyRepository body = BodyRepository.get(this);
        if (body == null || !BodyMetric.WEIGHT.valid(kg)) {
            return;
        }
        body.saveManual(Measurement.manual(UUID.randomUUID().toString(), BodyMetric.WEIGHT, null, kg, now,
                ZoneId.systemDefault()), new DataCallback<Void>() {
            @Override
            public void onSuccess(Void saved) {
                // The row already shows the new weight.
            }

            @Override
            public void onError(Exception error) {
                showMessage(R.string.gx_couldnt_save);
            }
        });
    }

    private void choosePhoto() {
        new MaterialAlertDialogBuilder(this).setTitle(R.string.photo_title)
                .setItems(new String[]{getString(R.string.photo_camera), getString(R.string.photo_gallery)},
                        (dialog, choice) -> {
                            try {
                                if (choice == 0) {
                                    camera.launch(null);
                                } else {
                                    gallery.launch("image/*");
                                }
                            } catch (ActivityNotFoundException error) {
                                showMessage(R.string.error_no_app);
                            }
                        }).show();
    }

    private void savePhoto(Bitmap cameraPhoto, Uri uri) {
        Context app = getApplicationContext();
        new Thread(() -> {
            try {
                Bitmap picture = cameraPhoto != null ? cameraPhoto : ProfilePhotoStore.decode(app, uri);
                ProfilePhotoStore.save(app, picture);
                tell(R.string.photo_saved);
            } catch (IOException | SecurityException error) {
                tell(R.string.error_photo);
            }
        }).start();
    }

    private void tell(int message) {
        runOnUiThread(() -> {
            if (!isDestroyed()) {
                showMessage(message);
            }
        });
    }
}
