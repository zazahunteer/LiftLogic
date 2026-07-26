package com.liftlogic.app.ui;

import android.content.Context;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;

import com.liftlogic.app.R;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseTexts;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;

/** The names and the technique of the exercises in the language of the app. */
public final class ExerciseWords {
    private static final float SECOND_LINE = 0.72f;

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

    static ExerciseTexts.Entry of(Context context, Exercise exercise) {
        return texts(context).of(exercise.getId());
    }

    /** The name inside a sentence or where one line is all there is. */
    public static String name(Context context, Exercise exercise) {
        return texts(context).name(exercise);
    }

    /**
     * The name as a title. A translated one has the English name under it, because machines, videos and
     * other people use that one.
     */
    static CharSequence title(Context context, Exercise exercise) {
        String name = name(context, exercise);
        if (name.equals(exercise.getName())) {
            return name;
        }
        SpannableStringBuilder both = new SpannableStringBuilder(name).append('\n');
        int start = both.length();
        both.append(exercise.getName());
        both.setSpan(new RelativeSizeSpan(SECOND_LINE), start, both.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        both.setSpan(new ForegroundColorSpan(context.getColor(R.color.text_secondary)), start, both.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return both;
    }

    static boolean matches(Context context, Exercise exercise, String query) {
        return texts(context).matches(exercise, query);
    }
}
