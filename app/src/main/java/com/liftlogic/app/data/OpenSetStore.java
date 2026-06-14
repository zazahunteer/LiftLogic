package com.liftlogic.app.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;

import com.liftlogic.app.core.model.SetDraft;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The rows of the running workout that are not ticked yet, with the numbers the user already changed.
 * They live only on this phone and only until the workout ends.
 */
public final class OpenSetStore {
    private static final Gson JSON = new Gson();
    private static final String WORKOUT = "workout";

    private final SharedPreferences prefs;
    private final Map<String, List<SetDraft>> open = new HashMap<>();

    public OpenSetStore(Context context, String workoutId) {
        prefs = context.getApplicationContext().getSharedPreferences(
                "open_sets_" + Backend.localScope() + AppData.get().auth().uid(), Context.MODE_PRIVATE);
        if (!workoutId.equals(prefs.getString(WORKOUT, null))) {
            prefs.edit().clear().putString(WORKOUT, workoutId).apply();
        }
    }

    /** The rows of one exercise. Changes of this list are kept by {@link #save}. */
    public List<SetDraft> of(String exerciseId) {
        List<SetDraft> known = open.get(exerciseId);
        if (known == null) {
            known = read(exerciseId);
            open.put(exerciseId, known);
        }
        return known;
    }

    /** True when the user has already changed a number of a row that is not ticked. */
    public boolean hasOwnNumbers(List<String> exerciseIds) {
        for (String id : exerciseIds) {
            for (SetDraft draft : of(id)) {
                if (!draft.isUntouched() || draft.isAdded()) {
                    return true;
                }
            }
        }
        return false;
    }

    private List<SetDraft> read(String exerciseId) {
        try {
            SetDraft[] saved = JSON.fromJson(prefs.getString(exerciseId, "[]"), SetDraft[].class);
            return new ArrayList<>(Arrays.asList(saved));
        } catch (JsonSyntaxException damaged) {
            return new ArrayList<>();
        }
    }

    public void save(String exerciseId) {
        prefs.edit().putString(exerciseId, JSON.toJson(of(exerciseId))).apply();
    }
}
