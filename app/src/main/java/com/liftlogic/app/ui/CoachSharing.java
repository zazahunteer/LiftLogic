package com.liftlogic.app.ui;

import android.content.Context;
import android.net.Uri;
import android.view.View;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.liftlogic.app.R;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.ai.AiProviderType;
import com.liftlogic.app.data.ai.AiSession;
import com.liftlogic.app.data.ai.AiState;
import com.liftlogic.app.data.ai.CoachPacket;
import com.liftlogic.app.data.ai.SharePolicy;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/** What the coach may receive: the question before the first request, and "What is sent?" at any time. */
final class CoachSharing {
    private static final int FORM_PADDING_DP = 24;
    private static final int SHEET_PADDING_DP = 18;

    private final CoachFragment coach;
    private final AiSession session;

    CoachSharing(CoachFragment coach, AiSession session) {
        this.coach = coach;
        this.session = session;
    }

    /** True when the user chose what the current recipient may receive. */
    boolean isDecided() {
        return session.state().sharingDecided(session.state().activeRecipient());
    }

    String recipientLabel() {
        AiState state = session.state();
        if (state.mode != AiState.Mode.OWN || state.provider == null) {
            return AiProviderType.BUILT_IN.label;
        }
        if (state.provider == AiProviderType.CUSTOM && state.baseUrl != null) {
            return state.provider.label + " (" + Uri.parse(state.baseUrl).getHost() + ")";
        }
        return state.provider.label;
    }

    private boolean hasNoRecipient() {
        return session.state().mode == AiState.Mode.OWN && session.state().provider == null;
    }

    /** Remembers what went to one recipient under its current sharing choice. */
    void capture(SentData sent, CoachPacket.Result packet, String recipient) {
        sent.packet = packet;
        sent.recipientKey = recipient;
        sent.recipientLabel = SharePolicy.builtInKey().equals(recipient)
                ? AiProviderType.BUILT_IN.label : recipientLabel();
        sent.consentTime = session.state().sharingSince(recipient);
    }

    /**
     * Nothing about the user is sent before they choose, for this recipient,
     * which categories it may receive. A new provider is asked again.
     */
    void ask() {
        ask(null);
    }

    /** @param then what waits for the answer, for example the question that was just typed, or null */
    void ask(Runnable then) {
        if (hasNoRecipient()) {
            return;
        }
        Context context = coach.requireContext();
        String recipient = session.state().activeRecipient();
        SharePolicy.Category[] all = SharePolicy.Category.values();
        Set<SharePolicy.Category> current = session.state().allowed(recipient);
        LinearLayout form = PageUi.column(context);
        int pad = PageUi.dp(context, FORM_PADDING_DP);
        form.setPadding(pad, PageUi.dp(context, 4), pad, 0);
        form.addView(PageUi.text(context, context.getString(R.string.bx_share_text), R.style.Text_Secondary));
        CheckBox[] boxes = new CheckBox[all.length];
        for (int i = 0; i < all.length; i++) {
            boxes[i] = new MaterialCheckBox(context);
            boxes[i].setText(CoachTexts.category(context, all[i]));
            boxes[i].setChecked(current.contains(all[i]));
            boxes[i].setMinHeight(context.getResources().getDimensionPixelSize(R.dimen.touch_target));
            form.addView(boxes[i]);
        }
        ScrollView scrollable = new ScrollView(context);
        scrollable.addView(form);
        new MaterialAlertDialogBuilder(context)
                .setTitle(context.getString(R.string.bx_share_title, recipientLabel()))
                .setView(scrollable)
                .setPositiveButton(R.string.bx_share_selected, (dialog, which) -> {
                    Set<SharePolicy.Category> chosen = SharePolicy.none();
                    for (int i = 0; i < all.length; i++) {
                        if (boxes[i].isChecked()) {
                            chosen.add(all[i]);
                        }
                    }
                    decide(recipient, chosen, then);
                })
                .setNeutralButton(R.string.bx_share_nothing, (dialog, which) -> decide(recipient,
                        SharePolicy.none(), then))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void decide(String recipient, Set<SharePolicy.Category> chosen, Runnable then) {
        session.state().decide(recipient, chosen, System.currentTimeMillis());
        session.save();
        session.forgetPackets();
        // The older one-time flag stays true for older code paths that read it.
        AppData.get().getProfile().setAiConsent(true);
        AppData.get().saveProfile();
        coach.review().restart();
        if (then != null) {
            then.run();
        }
    }

    private String names(Set<SharePolicy.Category> categories, String separator) {
        List<String> names = new ArrayList<>();
        for (SharePolicy.Category category : CoachPacket.sorted(categories)) {
            names.add(CoachTexts.category(coach.requireContext(), category));
        }
        return String.join(separator, names);
    }

    private String namesOrNone(Set<SharePolicy.Category> categories) {
        return categories.isEmpty() ? coach.getString(R.string.chat_no_categories) : names(categories, ", ");
    }

    /** Who answers, how much is left today, every value that would go out and what went out last. */
    void showDetails(View opener) {
        BaseActivity activity = (BaseActivity) coach.requireActivity();
        LinearLayout content = PageUi.column(activity);
        int pad = PageUi.dp(activity, SHEET_PADDING_DP);
        content.setPadding(pad, 0, pad, pad);
        addText(content, coach.getString(R.string.coach_what_is_sent), R.style.Text_Feature);
        BottomSheetDialog sheet = Sheets.show(activity, content, opener);
        if (hasNoRecipient()) {
            addText(content, coach.getString(R.string.chat_no_recipient), R.style.Text_Body);
            addText(content, coach.getString(R.string.coach_nothing_sent), R.style.Text_Secondary);
        } else {
            addRecipient(content);
            addButtons(content, sheet);
        }
        LinearLayout group = Rows.nextGroup(content);
        Rows.add(group, 0, coach.getString(R.string.coach_settings), coach.getString(R.string.coach_settings_row), null,
                () -> {
                    sheet.dismiss();
                    coach.openSettings();
                });
    }

    private void addRecipient(LinearLayout content) {
        AiState state = session.state();
        String recipient = state.activeRecipient();
        addText(content, coach.whoAnswers(), R.style.Text_Title);
        if (state.mode == AiState.Mode.BUILT_IN) {
            addText(content, coach.getString(R.string.ai_builtin_usage, state.builtInCount, AiState.BUILT_IN_DAILY_LIMIT),
                    R.style.Text_Secondary);
        }
        if (!isDecided()) {
            addText(content, coach.getString(R.string.coach_consent_needed), R.style.Text_Body);
            return;
        }
        addText(content, coach.getString(R.string.chat_eligible, namesOrNone(state.allowed(recipient))), R.style.Text_Body);
        if (!coach.review().isEmpty()) {
            addPacket(content, coach.getString(R.string.review_preview), coach.review().preview(recipient));
        }
        SentData draft = coach.chat().preview(recipient);
        if (draft != null) {
            addPacket(content, coach.getString(R.string.chat_preview), draft);
            addText(content, coach.getString(R.string.chat_no_transfer), R.style.Text_Secondary);
        }
        addAnswer(content, coach.review().answered());
        addAnswer(content, coach.chat().answered());
    }

    /** What the last answer really received, as long as the choice of that time still stands. */
    private void addAnswer(LinearLayout content, SentData answer) {
        if (answer != null && answer.consentTime == session.state().sharingSince(answer.recipientKey)) {
            addPacket(content, coach.getString(R.string.chat_answer_data, answer.recipientLabel), answer);
        }
    }

    private void addButtons(LinearLayout content, BottomSheetDialog sheet) {
        String recipient = session.state().activeRecipient();
        content.addView(PageUi.action(content.getContext(), coach.getString(isDecided() ? R.string.bx_data_change
                : R.string.coach_consent_review), false, () -> {
            sheet.dismiss();
            ask();
        }));
        if (isDecided()) {
            content.addView(PageUi.action(content.getContext(), coach.getString(R.string.bx_data_withdraw), false, () -> {
                sheet.dismiss();
                withdraw(recipient);
            }));
        }
    }

    private void withdraw(String recipient) {
        session.state().withdraw(recipient, System.currentTimeMillis());
        session.save();
        session.forgetPackets();
        coach.chat().forgetAnswered();
        coach.review().forgetAnswered();
        coach.review().showConsentNeeded();
        coach.message(coach.getString(R.string.bx_data_withdrawn));
    }

    private void addText(LinearLayout group, String text, int style) {
        group.addView(PageUi.text(coach.requireContext(), text, style));
    }

    private void addPacket(LinearLayout content, String title, SentData sent) {
        CoachPacket.Result packet = sent.packet;
        LinearLayout details = PageUi.column(coach.requireContext());
        addText(details, coach.getString(R.string.bx_data_as_of, packet.asOf) + "\n" + namesOrNone(packet.used),
                R.style.Text_Body);
        if (sent.historyTurns > 0) {
            addText(details, coach.getString(R.string.chat_history_turns, sent.historyTurns), R.style.Text_Secondary);
        }
        if (sent.historySummary) {
            addText(details, coach.getString(R.string.chat_history_summary), R.style.Text_Secondary);
        }
        Iterator<String> blocks = packet.json.keys();
        while (blocks.hasNext()) {
            String key = blocks.next();
            Object block = packet.json.opt(key);
            if (block instanceof JSONObject || block instanceof JSONArray) {
                addValues(details, key, block);
            }
        }
        for (SharePolicy.DeviceCategory category : packet.keptOnDevice) {
            addText(details, coach.getString(R.string.bx_data_kept) + " · "
                    + CoachTexts.kept(coach.requireContext(), category), R.style.Text_Caption);
        }
        ExerciseContent.addDisclosure(content, title, details, false);
    }

    private void addValues(LinearLayout group, String key, Object value) {
        String label = key.replaceAll("([a-z])([A-Z])", "$1 $2").replace('_', ' ');
        if (value instanceof JSONObject) {
            JSONObject object = (JSONObject) value;
            Iterator<String> fields = object.keys();
            while (fields.hasNext()) {
                String field = fields.next();
                addValues(group, label + " · " + field, object.opt(field));
            }
        } else if (value instanceof JSONArray) {
            JSONArray entries = (JSONArray) value;
            for (int i = 0; i < entries.length(); i++) {
                addValues(group, label, entries.opt(i));
            }
        } else {
            addText(group, label + " · " + value, R.style.Text_Secondary);
        }
    }
}
