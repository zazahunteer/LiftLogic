package com.liftlogic.app.ui;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.text.TextUtils;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.VoiceSetParser;
import com.liftlogic.app.core.model.Pounds;

import java.util.ArrayList;
import java.util.List;

/** "Say the set": the speech recognition of the phone fills one row. The tick is still the user's. */
final class SetVoice {
    private static final String STATE = "voice_set";

    private final WorkoutActivity screen;
    private final ActivityResultLauncher<Intent> input;
    /** The row that waits for the numbers. */
    private String setId;

    /** Created with the activity: it has to register for results before it starts. */
    SetVoice(WorkoutActivity screen) {
        this.screen = screen;
        input = screen.registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
            ArrayList<String> heard = WorkoutActivity.hasData(result)
                    ? result.getData().getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS) : null;
            if (heard != null && !heard.isEmpty()) {
                fill(heard.get(0));
            }
        });
    }

    void save(Bundle out) {
        out.putString(STATE, setId);
    }

    void restore(Bundle saved) {
        setId = saved == null ? null : saved.getString(STATE);
    }

    void listen(String forSet) {
        setId = forSet;
        Intent listen = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language())
                .putExtra(RecognizerIntent.EXTRA_PROMPT, screen.getString(R.string.voice_prompt));
        try {
            input.launch(listen);
        } catch (ActivityNotFoundException noSpeechApp) {
            screen.showMessage(R.string.error_no_app);
        }
    }

    /** The language of the app when the parser knows it, otherwise English. */
    private String language() {
        String language = screen.getResources().getConfiguration().getLocales().get(0).getLanguage();
        // Older Android versions call Hebrew "iw".
        return "ru".equals(language) ? "ru-RU" : "he".equals(language) || "iw".equals(language) ? "he-IL" : "en-US";
    }

    /** Puts what was heard into the row and says it. Nothing is logged by this. */
    private void fill(String spoken) {
        SetLine line = screen.table() == null || setId == null ? null : screen.table().line(setId);
        if (line == null) {
            // The set may have gone while the user was speaking, for example by a sync.
            return;
        }
        VoiceSetParser.Result heard = VoiceSetParser.parse(spoken);
        if (heard == null || !heard.hasWeight && !heard.hasReps) {
            screen.showMessage(screen.getString(R.string.voice_not_understood, spoken));
            return;
        }
        List<String> understood = new ArrayList<>();
        Double kilograms = null;
        if (heard.hasWeight) {
            kilograms = heard.unit == VoiceSetParser.Unit.KILOGRAMS ? heard.weight
                    : heard.unit == VoiceSetParser.Unit.POUNDS ? Pounds.toKilograms(heard.weight)
                    : WeightUnits.kg(heard.weight);
            understood.add(Formats.weight(WeightUnits.display(kilograms)) + " " + WeightUnits.unit());
        }
        if (heard.hasReps) {
            understood.add(Formats.count(screen, R.plurals.rd_reps, heard.reps));
        }
        line.fill(kilograms, heard.hasReps ? heard.reps : null);
        screen.showMessage(screen.getString(R.string.voice_heard, spoken, TextUtils.join(" × ", understood)));
    }
}
