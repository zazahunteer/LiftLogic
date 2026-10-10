package com.liftlogic.app.ui;

import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;
import com.liftlogic.app.R;
import com.liftlogic.app.core.readiness.ReadinessSnapshot;
import com.liftlogic.app.core.readiness.TrainingAdvisor;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.DayLog;

import java.time.LocalDate;

/** The advice for the workout of today, from how the user feels. Nothing changes until the user agrees. */
final class TodayAdvice {
    private final TodayFragment today;
    private final TrainingAdvisor advisor = new TrainingAdvisor();
    private final View adviceBlock;
    private final TextView adviceText;
    private final View adviceActions;
    private final MaterialButton adviceApply;
    private final Button adviceKeep;
    /** The user closed today's suggestion. It stays closed until the screen is opened again. */
    private boolean adviceDismissed;
    /** Under the card of the next workout. */
    private final int ordinaryPosition;

    TodayAdvice(TodayFragment today, View root) {
        this.today = today;
        adviceBlock = root.findViewById(R.id.adviceBlock);
        adviceText = root.findViewById(R.id.adviceText);
        adviceActions = root.findViewById(R.id.adviceActions);
        adviceApply = root.findViewById(R.id.adviceApply);
        adviceKeep = root.findViewById(R.id.adviceKeep);
        ordinaryPosition = ((ViewGroup) adviceBlock.getParent()).indexOfChild(adviceBlock);
    }

    /** @return true when there is advice on the screen, so nothing else gives a second one */
    boolean render(ReadinessSnapshot snapshot) {
        AppData data = AppData.get();
        DayLog log = data.days().of(LocalDate.now().toEpochDay());
        boolean pain = advisor.suggest(snapshot) == TrainingAdvisor.Level.AVOID_PAIN;
        // Next to pain a tired day may still offer a lighter session; pain itself changes no numbers.
        TrainingAdvisor.Level level = pain ? advisor.suggestByScore(snapshot) : advisor.suggest(snapshot);
        boolean urgent = level == TrainingAdvisor.Level.SEEK_HELP;
        placeUrgent(urgent);
        // Pain and urgent symptoms stay on the screen until the answers change. Other advice can be closed.
        boolean worthShowing = pain || urgent || (!adviceDismissed && level != TrainingAdvisor.Level.AS_PLANNED
                && level != TrainingAdvisor.Level.NEED_CHECK_IN);
        adviceBlock.setVisibility(worthShowing ? View.VISIBLE : View.GONE);
        if (!worthShowing) {
            // One closed suggestion is enough for now; another one would only take its place.
            return adviceDismissed;
        }
        boolean changesWorkout = advisor.adviceFor(level) != null;
        boolean locked = data.getProfile().planLocked();
        boolean applied = log != null && level.name().equals(log.getAdaptation());
        String text = !pain ? ReadinessText.advice(today.requireContext(), level)
                : PainText.advice(today.requireContext(), snapshot, data.exercisesOfToday())
                        + (changesWorkout ? "\n\n" + ReadinessText.advice(today.requireContext(), level) : "");
        if (changesWorkout && locked) {
            text += " " + today.getString(R.string.advice_locked);
        } else if (applied) {
            text += " " + today.getString(R.string.advice_applied);
        }
        adviceText.setText(text);
        if (urgent) {
            showUrgentAction();
            return true;
        }
        boolean offers = changesWorkout && !locked;
        adviceActions.setVisibility(offers || !pain ? View.VISIBLE : View.GONE);
        adviceApply.setVisibility(offers ? View.VISIBLE : View.GONE);
        adviceApply.setText(applied ? R.string.advice_undo : R.string.advice_apply);
        adviceKeep.setVisibility(offers && applied || pain ? View.GONE : View.VISIBLE);
        adviceKeep.setText(offers ? R.string.advice_keep : R.string.gx_close);
        adviceApply.setOnClickListener(button -> setAdaptation(applied ? null : level.name()));
        adviceKeep.setOnClickListener(button -> {
            adviceDismissed = true;
            today.render();
        });
        return true;
    }

    /** Possible emergency: first on the page, with the red border of the full notice. */
    private void placeUrgent(boolean urgent) {
        ViewGroup page = (ViewGroup) adviceBlock.getParent();
        int position = urgent ? 0 : ordinaryPosition;
        if (page.indexOfChild(adviceBlock) != position) {
            page.removeView(adviceBlock);
            page.addView(adviceBlock, position);
        }
        int gap = today.getResources().getDimensionPixelSize(R.dimen.space_m);
        LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) adviceBlock.getLayoutParams();
        params.topMargin = urgent ? 0 : gap;
        params.bottomMargin = urgent ? gap : 0;
        adviceBlock.setBackgroundResource(urgent ? R.drawable.bg_notice_urgent : R.drawable.bg_group);
        adviceText.setTextAppearance(urgent ? R.style.Text_Body : R.style.Text_Secondary);
        adviceText.setTextColor(today.requireContext().getColor(R.color.text));
    }

    /** One button: the whole notice with the phone dialer. There is no way to close this one. */
    private void showUrgentAction() {
        adviceActions.setVisibility(View.VISIBLE);
        adviceKeep.setVisibility(View.GONE);
        adviceApply.setVisibility(View.VISIBLE);
        adviceApply.setText(R.string.gx_urgent_title);
        adviceApply.setOnClickListener(button ->
                today.startActivity(new Intent(today.requireContext(), ReadinessActivity.class)));
    }

    /** The user agreed (or took the agreement back). Only now the targets of today change. */
    private void setAdaptation(String level) {
        DayLog day = AppData.get().days().today();
        day.setAdaptation(level);
        AppData.get().days().save(day);
        today.render();
    }
}
