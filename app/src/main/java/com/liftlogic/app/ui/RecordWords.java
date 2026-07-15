package com.liftlogic.app.ui;

import android.content.Context;

import com.liftlogic.app.R;
import com.liftlogic.app.core.model.StrengthRecord;

/** The words of a record that the user typed. */
final class RecordWords {
    private RecordWords() {
    }

    static String type(Context context, StrengthRecord.Type type) {
        switch (type) {
            case ACTUAL_ONE_REP_MAX:
                return context.getString(R.string.gx_type_one_rm);
            case STARTING_LOAD:
                return context.getString(R.string.gx_type_starting_load);
            default:
                return context.getString(R.string.gx_type_best_set);
        }
    }

    /** "100 kg × 5", "120 kg" for a single or starting load, "Body weight × 12". */
    static String value(Context context, StrengthRecord record) {
        Double kg = record.getWeightKg();
        Integer reps = record.getReps();
        String weight = kg == null ? null : Formats.weight(WeightUnits.display(kg)) + " " + WeightUnits.unit();
        StrengthRecord.Type type = record.typeOrDefault();
        if (type == StrengthRecord.Type.BEST_SET) {
            if (weight == null) {
                return context.getString(R.string.gx_bodyweight_reps, reps == null ? 0 : reps);
            }
            if (record.isAddedLoad()) {
                return context.getString(R.string.gx_bodyweight_plus, weight, reps == null ? 0 : reps);
            }
            return weight + " × " + (reps == null ? 0 : reps);
        }
        return weight == null ? "" : weight;
    }
}
