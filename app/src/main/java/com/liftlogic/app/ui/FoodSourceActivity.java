package com.liftlogic.app.ui;

import android.content.Context;
import android.widget.LinearLayout;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import com.liftlogic.app.R;
import com.liftlogic.app.core.health.ConnectionState;
import com.liftlogic.app.core.nutrition.NutritionDay;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.health.HealthAccess;
import com.liftlogic.app.data.health.HealthReadResult;

import java.util.Map;

/** Connections > Food diary: the day totals of one food app, or typed by hand. Two apps are never added together. */
public class FoodSourceActivity extends SourceActivity {
    private final ActivityResultLauncher<String[]> permissions =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                if (!HealthAccess.granted(this, HealthAccess.READ_NUTRITION)) {
                    showMessage(R.string.conn_not_allowed);
                }
                read();
                redraw();
            });

    @Override
    int title() {
        return R.string.conn_food;
    }

    static ConnectionState state(Context context) {
        return ConnectionState.of(HealthAccess.isSupported(),
                HealthAccess.granted(context, HealthAccess.READ_NUTRITION), newest());
    }

    static long newest() {
        HealthReadResult result = AppData.get().health().getResult();
        return result == null ? 0 : result.newestFood();
    }

    @Override
    void draw(LinearLayout content) {
        ConnectionState state = state(this);
        addState(content, state, newest());
        boolean connected = state == ConnectionState.WAITING || state == ConnectionState.WORKING;
        if (connected) {
            addReadProblem(content);
        } else {
            addNote(content, getString(R.string.bx_conn_food_gives));
        }
        addSources(content, connected);
        if (state == ConnectionState.NOT_CONNECTED || state == ConnectionState.WAITING) {
            addNote(content, getString(R.string.bx_food_howto));
        }
        if (state == ConnectionState.NOT_CONNECTED) {
            content.addView(PageUi.action(this, getString(R.string.conn_allow), true, this::connect));
        }
        if (connected) {
            HealthReadResult result = AppData.get().health().getResult();
            Rows.add(Rows.nextGroup(content), 0, getString(R.string.bx_sync_now), getString(R.string.bx_last_refresh,
                    result == null || result.cached ? getString(R.string.bx_never)
                            : ConnectionWords.when(this, result.readAtMillis)), null, () -> {
                read();
                redraw();
            });
            addDisconnect(content, () -> {
                HealthAccess.setOff(this, true, HealthAccess.READ_NUTRITION);
                choose(null);
            });
        }
    }

    private void connect() {
        HealthAccess.setOff(this, false, HealthAccess.READ_NUTRITION);
        if (HealthAccess.granted(this, HealthAccess.READ_NUTRITION)) {
            read();
            redraw();
        } else {
            permissions.launch(HealthAccess.NUTRITION_PERMISSIONS);
        }
    }

    /** One food source per account. */
    private void addSources(LinearLayout content, boolean connected) {
        String chosen = AppData.get().getProfile().getNutritionSource();
        Rows.section(content, getString(R.string.gx_source_title));
        LinearLayout sources = Rows.group(content);
        addSource(sources, getString(R.string.food_source_manual_title), getString(R.string.food_source_manual_text),
                chosen == null, null);
        HealthReadResult result = AppData.get().health().getResult();
        boolean listed = chosen == null;
        if (connected && result != null) {
            for (Map.Entry<String, Map<Long, NutritionDay>> app : result.nutritionBySource.entrySet()) {
                listed |= app.getKey().equals(chosen);
                addSource(sources, NutritionText.source(this, app.getKey()), describe(app.getValue()),
                        app.getKey().equals(chosen), app.getKey());
            }
        }
        if (!listed) {
            // Chosen earlier or on another phone, and nothing of it is on this one.
            addSource(sources, NutritionText.source(this, chosen), getString(R.string.conn_waiting), true, chosen);
        }
    }

    private void addSource(LinearLayout group, String name, String note, boolean selected, String source) {
        Rows.add(group, 0, name, note, selected ? getString(R.string.selected) : null, () -> {
            choose(source);
            redraw();
        });
    }

    private String describe(Map<Long, NutritionDay> days) {
        boolean energy = false;
        boolean protein = false;
        for (NutritionDay day : days.values()) {
            energy |= day.getKcal() != null;
            protein |= day.getProteinG() != null;
        }
        String fields = !energy ? getString(R.string.food_fields_no_energy)
                : !protein ? getString(R.string.food_fields_no_protein) : getString(R.string.food_fields_ok);
        return getString(R.string.food_source_days, days.size(), fields);
    }

    private static void choose(String source) {
        AppData data = AppData.get();
        data.getProfile().setNutritionSource(source);
        data.saveProfile();
        data.health().getNutrition().clear();
        HealthReadResult result = data.health().getResult();
        if (source != null && result != null && result.nutritionBySource.get(source) != null) {
            data.health().getNutrition().putAll(result.nutritionBySource.get(source));
        }
    }
}
