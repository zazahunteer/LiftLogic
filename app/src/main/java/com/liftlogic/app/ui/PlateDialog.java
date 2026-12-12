package com.liftlogic.app.ui;

import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;
import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.PlateCalculator;
import com.liftlogic.app.core.engine.PlateResult;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.PlateStack;

import java.util.ArrayList;
import java.util.List;

/** Which plates go on each side of the bar. */
final class PlateDialog implements TextWatcher {
    private static final double MAX_BAR = 100;

    private final Context context;
    private final Gym gym;
    private final EditText target;
    private final EditText bar;
    private final TextView result;

    private PlateDialog(Context context, Gym gym, View view) {
        this.context = context;
        this.gym = gym;
        target = view.findViewById(R.id.plateTarget);
        bar = view.findViewById(R.id.plateBar);
        result = view.findViewById(R.id.plateResult);
    }

    /** @param weight the weight of the next set, or 0 when it is not known */
    static void show(Context context, Gym gym, double weight) {
        View view = LayoutInflater.from(context).inflate(R.layout.dialog_plates, null);
        PlateDialog plates = new PlateDialog(context, gym, view);
        ((TextInputLayout) view.findViewById(R.id.plateBarBox)).setHint(
                context.getString(R.string.gx_plates_bar_hint, WeightUnits.unit()));
        ((TextInputLayout) view.findViewById(R.id.plateTargetBox)).setHint(
                context.getString(R.string.plates_target_hint, WeightUnits.unit()));
        ((TextView) view.findViewById(R.id.plateBasis)).setText(basis(context, gym));
        plates.bar.setText(shown(gym.getBarWeight()));
        plates.target.addTextChangedListener(plates);
        plates.bar.addTextChangedListener(plates);
        plates.target.setText(shown(weight > 0 ? weight : gym.getBarWeight()));
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.plates_title)
                .setView(view)
                .setPositiveButton(R.string.ok, null)
                .show();
    }

    private static String basis(Context context, Gym gym) {
        List<PlateStack> plates = gym.getPlates();
        return context.getString(R.string.gx_plates_basis_note, shown(plates.get(0).getWeight()),
                shown(plates.get(plates.size() - 1).getWeight()), WeightUnits.unit());
    }

    private static String shown(double kilograms) {
        return Formats.weight(WeightUnits.display(kilograms));
    }

    @Override
    public void beforeTextChanged(CharSequence text, int start, int count, int after) {
    }

    @Override
    public void onTextChanged(CharSequence text, int start, int before, int count) {
    }

    @Override
    public void afterTextChanged(Editable text) {
        result.setText(describe(context, gym, Formats.number(target, -1), Formats.number(bar, -1)));
    }

    /** The plates of each side for a weight in kilograms, on the bar of the gym. */
    static String describe(Context context, Gym gym, double kilograms) {
        return describe(context, gym, WeightUnits.display(kilograms), WeightUnits.display(gym.getBarWeight()));
    }

    /** Both weights are in the unit of the screen. */
    private static String describe(Context context, Gym gym, double targetWeight, double barWeight) {
        if (targetWeight < 0 || barWeight < 0 || barWeight > WeightUnits.display(MAX_BAR)) {
            return context.getString(R.string.error_weight);
        }
        if (targetWeight < barWeight) {
            return context.getString(R.string.plates_bar_only);
        }
        // Counted in the unit on the plates, so no rounding of the conversion gets into the answer.
        List<PlateStack> stacks = new ArrayList<>();
        for (PlateStack stack : gym.getPlates()) {
            stacks.add(new PlateStack(WeightUnits.display(stack.getWeight()), stack.getPairs()));
        }
        PlateResult plates = new PlateCalculator().solve(targetWeight, barWeight, stacks);
        if (plates.getPlatesPerSide().isEmpty()) {
            return context.getString(R.string.plates_empty_bar);
        }
        StringBuilder perSide = new StringBuilder();
        for (double plate : plates.getPlatesPerSide()) {
            if (perSide.length() > 0) {
                perSide.append(" + ");
            }
            perSide.append(Formats.weight(plate));
        }
        return plates.isExact()
                ? context.getString(R.string.plates_exact, perSide)
                : context.getString(R.string.plates_closest, Formats.weight(plates.getTotalWeight()),
                        WeightUnits.unit(), perSide);
    }
}
