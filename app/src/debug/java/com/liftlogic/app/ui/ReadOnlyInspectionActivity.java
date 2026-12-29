package com.liftlogic.app.ui;

import android.os.Bundle;
import android.widget.TextView;

import com.google.firebase.firestore.DocumentSnapshot;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.data.Backend;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public class ReadOnlyInspectionActivity extends BaseActivity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        TextView message = new TextView(this);
        message.setText("Read-only inspection");
        setContentView(message);
        if (Backend.emulated() || !new File(getFilesDir(), "qa-inspection").exists()
                || Backend.auth().getCurrentUser() == null) {
            message.setText("Inspection disabled");
            return;
        }
        Backend.db().collection("users").document(Backend.auth().getCurrentUser().getUid()).collection("workouts").get()
                .addOnCompleteListener(this, result -> {
                    if (!result.isSuccessful()) {
                        message.setText("Read unavailable");
                        return;
                    }
                    try {
                        JSONArray report = new JSONArray();
                        for (DocumentSnapshot doc : result.getResult().getDocuments()) {
                            Workout w = doc.toObject(Workout.class);
                            if (w == null) {
                                continue;
                            }
                            for (SetEntry set : w.getSets()) {
                                Exercise exercise = ExerciseCatalog.byId(set.getExerciseId());
                                if (exercise != null && exercise.getName().toLowerCase(Locale.ROOT)
                                        .contains("squat")) {
                                    JSONObject row = new JSONObject();
                                    row.put("exerciseId", set.getExerciseId());
                                    row.put("exercise", exercise.getName());
                                    row.put("storedWeightKg", set.getWeight());
                                    row.put("reps", set.getReps());
                                    row.put("rir", set.effortKnown() ? set.getRir() : JSONObject.NULL);
                                    row.put("setType", set.getType());
                                    row.put("workoutFinished", w.isFinished());
                                    row.put("recordedAt", w.getDateMillis());
                                    row.put("estimatedMaxKg", set.estimatedMax());
                                    report.put(row);
                                }
                            }
                        }
                        File file = new File(getExternalFilesDir(null), "existing-squat-inputs.json");
                        try (FileOutputStream out = new FileOutputStream(file)) {
                            out.write(report.toString(2).getBytes(StandardCharsets.UTF_8));
                        }
                        message.setText("Read-only inspection complete");
                    } catch (Exception error) {
                        message.setText("Inspection could not be written");
                    }
                });
    }
}
