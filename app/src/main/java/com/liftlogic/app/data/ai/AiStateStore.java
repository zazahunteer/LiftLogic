package com.liftlogic.app.data.ai;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Saves one user's {@link AiState} in a private settings file of that user.
 * The API key is not part of it.
 */
public class AiStateStore {

    private static final String KEY = "state";
    private static final String KEY_REPORT = "weekly_report";
    private static final String KEY_REPORT_DAY = "weekly_report_day";
    private static final String KEY_REPORT_SHARE = "weekly_report_share";

    private static final String KEY_DECISION = "weekly_report_decision_";

    /** What the user did with one suggestion of the stored review. */
    public enum Decision { OPEN, ACCEPTED, DECLINED }

    private final SharedPreferences file;

    public AiStateStore(Context context, String scope) {
        file = context.getApplicationContext().getSharedPreferences("liftlogic_ai_" + scope, Context.MODE_PRIVATE);
    }

    public AiState load() {
        return AiState.fromJson(file.getString(KEY, null));
    }

    public void save(AiState state) {
        file.edit().putString(KEY, state.toJson()).apply();
    }

    /**
     * The weekly review is cached per user, so another account never sees it, and per
     * recipient and sharing choice, so a withdrawn or changed choice never shows (or
     * reuses) a review built from data that may no longer be used.
     */
    public String getWeeklyReport(long epochDay, String shareKey) {
        boolean same = file.getLong(KEY_REPORT_DAY, -1) == epochDay
                && shareKey.equals(file.getString(KEY_REPORT_SHARE, null));
        return same ? file.getString(KEY_REPORT, null) : null;
    }

    public void setWeeklyReport(String report, long epochDay, String shareKey) {
        SharedPreferences.Editor editor = file.edit().putString(KEY_REPORT, report).putLong(KEY_REPORT_DAY, epochDay)
                .putString(KEY_REPORT_SHARE, shareKey);
        // Decisions belong to the suggestions of one review.
        for (int i = 0; i < CoachReport.MAX_SUGGESTIONS; i++) {
            editor.remove(KEY_DECISION + i);
        }
        editor.apply();
    }

    /** The review stays on this phone for the day, so an accepted suggestion must not be offered again. */
    public Decision decision(int suggestion) {
        int saved = file.getInt(KEY_DECISION + suggestion, 0);
        return saved < 0 || saved >= Decision.values().length ? Decision.OPEN : Decision.values()[saved];
    }

    public void decide(int suggestion, Decision decision) {
        file.edit().putInt(KEY_DECISION + suggestion, decision.ordinal()).apply();
    }

    public void clear() {
        file.edit().clear().apply();
    }
}
