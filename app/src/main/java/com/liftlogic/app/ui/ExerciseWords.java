package com.liftlogic.app.ui;

import android.content.Context;

import com.liftlogic.app.R;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseTexts;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;

/** The names and the technique of the exercises in the language of the app. */
public final class ExerciseWords {
    private static ExerciseTexts texts;
    private static String language;

    private ExerciseWords() {
    }

    /** Read from the resources once for each language. */
    static synchronized ExerciseTexts texts(Context context) {
        String wanted = context.getString(R.string.language_tag);
        if (texts == null || !wanted.equals(language)) {
            try (Reader file = new InputStreamReader(
                    context.getResources().openRawResource(R.raw.exercises), StandardCharsets.UTF_8)) {
                texts = new ExerciseTexts(file);
                language = wanted;
            } catch (IOException impossible) {
                throw new IllegalStateException("the exercise texts are part of the app", impossible);
            }
        }
        return texts;
    }

    /** The name inside a sentence or where one line is all there is. */
    public static String name(Context context, Exercise exercise) {
        return texts(context).name(exercise);
    }
}
