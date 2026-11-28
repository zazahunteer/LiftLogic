package com.liftlogic.app.data.ai;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Everything the app remembers about one user's AI settings and usage,
 * except the API key itself (that lives encrypted in {@link CredentialStore}).
 *
 * Plain Java with a JSON form, saved per user by {@link AiStateStore}, so the
 * router logic can be tested on the computer.
 */
public class AiState {
    public enum Mode { BUILT_IN, OWN }

    /** The connection status shown to the user. Only a successful real request gives CONNECTED. */
    public enum Status {
        NOT_SET_UP,
        /** A key is saved but no test request has passed with it and this model yet. */
        KEY_SAVED,
        CONNECTED,
        INVALID_KEY,
        NO_PERMISSION,
        /** Credits or quota ran out; the provider is not asked again until "Check again" or the cooldown ends. */
        QUOTA_PAUSED,
        MODEL_UNAVAILABLE,
        /** The last test failed for another reason (no internet, timeout, provider error). */
        TEST_FAILED
    }

    /** After a quota failure the paid provider is left alone this long, unless the user checks again. */
    public static final long QUOTA_COOLDOWN_MILLIS = 6 * 3600_000L;
    /**
     * Questions per user per day to the free built-in AI. The app's Firebase
     * project has a shared quota for all users; this limit keeps it fair and
     * is shown to the user, so the free AI never looks unlimited.
     */
    public static final int BUILT_IN_DAILY_LIMIT = 30;

    public Mode mode = Mode.BUILT_IN;
    public AiProviderType provider;
    public String model;
    /** Only for the custom provider. */
    public String baseUrl;
    public boolean fallbackEnabled;
    /** The user read that a fallback sends the question to another provider, and agreed. */
    public boolean fallbackConsented;
    public Status status = Status.NOT_SET_UP;
    public String statusDetail;
    public long statusAtMillis;
    /** The own provider is not used before this moment (quota cooldown or a long rate limit). */
    public long pausedUntilMillis;

    /** The user's monthly limit in US dollars; 0 means no limit. Works only when prices are known. */
    public double budgetUsd;
    /** The user's monthly limit in tokens; 0 means no limit. Always works when usage is reported. */
    public long monthlyTokenLimit;
    /** Prices the user typed (US dollars per million tokens); 0 means "use the known price, if any". */
    public double priceInPerMillion;
    public double priceOutPerMillion;

    /** Usage of the own provider in the current month, as reported by the provider. */
    public String usageMonth;
    public long monthInputTokens;
    public long monthOutputTokens;
    public int monthRequests;
    public double monthCostUsd;
    /** Requests whose cost is unknown (no price for the model). */
    public int monthUnpricedRequests;
    /** Requests for which the provider did not report tokens. */
    public int monthUnreportedRequests;

    /** The built-in AI's daily counter. */
    public long builtInDay;
    public int builtInCount;

    /** The last answer, for the "last request" line in the settings. */
    public Integer lastInputTokens;
    public Integer lastOutputTokens;
    public String lastModel;

    /**
     * What the user allowed each recipient to receive (recipient key to category names).
     * A recipient missing here has not been asked yet; an empty set
     * means "ask without my data". See {@link SharePolicy}.
     */
    public final Map<String, Set<String>> sharing = new HashMap<>();
    /** When each recipient's choice was made; older chat messages are not sent to it. */
    public final Map<String, Long> sharingSince = new HashMap<>();

    /** The recipient of the current mode: the user's provider, or the built-in AI. */
    public String activeRecipient() {
        return mode == Mode.OWN ? SharePolicy.recipientKey(provider, baseUrl) : SharePolicy.builtInKey();
    }

    public boolean sharingDecided(String recipient) {
        return sharing.containsKey(recipient);
    }

    /** The categories this recipient may receive; empty when nothing was approved or nothing was decided. */
    public Set<SharePolicy.Category> allowed(String recipient) {
        Set<String> names = sharing.get(recipient);
        return names == null ? SharePolicy.none() : SharePolicy.parse(names);
    }

    /**
     * Saves a choice. Whenever the choice changes, the conversation before it is
     * no longer sent to this recipient, so an older context is never resent.
     */
    public void decide(String recipient, Set<SharePolicy.Category> categories, long nowMillis) {
        Set<String> names = new TreeSet<>();
        for (SharePolicy.Category category : categories) {
            names.add(category.name());
        }
        Set<String> before = sharing.get(recipient);
        if (before == null || !before.equals(names)) {
            sharingSince.put(recipient, nowMillis);
        }
        sharing.put(recipient, names);
    }

    /** Withdraws every approval of a recipient; it will be asked again. */
    public void withdraw(String recipient, long nowMillis) {
        sharing.remove(recipient);
        sharingSince.put(recipient, nowMillis);
    }

    public long sharingSince(String recipient) {
        Long since = sharingSince.get(recipient);
        return since == null ? 0 : since;
    }

    /** True when requests may go to the user's provider right now. */
    public boolean ownUsable(long nowMillis) {
        return mode == Mode.OWN && provider != null && model != null && status == Status.CONNECTED
                && nowMillis >= pausedUntilMillis;
    }

    /** Moves the usage counters to a new month, and the built-in counter to a new day. */
    public void rollOver(long nowMillis, ZoneId zone) {
        LocalDate today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate();
        String month = today.getYear() + "-" + (today.getMonthValue() < 10 ? "0" : "") + today.getMonthValue();
        if (!month.equals(usageMonth)) {
            usageMonth = month;
            monthInputTokens = 0;
            monthOutputTokens = 0;
            monthRequests = 0;
            monthCostUsd = 0;
            monthUnpricedRequests = 0;
            monthUnreportedRequests = 0;
        }
        if (builtInDay != today.toEpochDay()) {
            builtInDay = today.toEpochDay();
            builtInCount = 0;
        }
    }

    /** True when the user's own monthly limit is reached. */
    public boolean budgetReached() {
        if (monthlyTokenLimit > 0 && monthInputTokens + monthOutputTokens >= monthlyTokenLimit) {
            return true;
        }
        return budgetUsd > 0 && monthCostUsd >= budgetUsd;
    }

    /** Adds one answer of the user's provider to the month. */
    public void recordOwnUsage(AiResult result, ModelPricing.Price price) {
        monthRequests++;
        lastModel = result.model;
        lastInputTokens = result.inputTokens;
        lastOutputTokens = result.outputTokens;
        if (!result.usageKnown()) {
            monthUnreportedRequests++;
            return;
        }
        monthInputTokens += result.inputTokens;
        monthOutputTokens += result.outputTokens;
        if (price == null) {
            monthUnpricedRequests++;
        } else {
            monthCostUsd += price.cost(result.inputTokens, result.outputTokens);
        }
    }

    public void setStatus(Status newStatus, String detail, long nowMillis) {
        status = newStatus;
        statusDetail = detail;
        statusAtMillis = nowMillis;
    }

    public String toJson() {
        try {
            JSONObject json = new JSONObject();
            json.put("mode", mode.name());
            json.put("provider", provider == null ? JSONObject.NULL : provider.name());
            json.put("model", model == null ? JSONObject.NULL : model);
            json.put("baseUrl", baseUrl == null ? JSONObject.NULL : baseUrl);
            json.put("fallbackEnabled", fallbackEnabled);
            json.put("fallbackConsented", fallbackConsented);
            json.put("status", status.name());
            json.put("statusDetail", statusDetail == null ? JSONObject.NULL : statusDetail);
            json.put("statusAt", statusAtMillis);
            json.put("pausedUntil", pausedUntilMillis);
            json.put("budgetUsd", budgetUsd);
            json.put("tokenLimit", monthlyTokenLimit);
            json.put("priceIn", priceInPerMillion);
            json.put("priceOut", priceOutPerMillion);
            json.put("usageMonth", usageMonth == null ? JSONObject.NULL : usageMonth);
            json.put("monthIn", monthInputTokens);
            json.put("monthOut", monthOutputTokens);
            json.put("monthRequests", monthRequests);
            json.put("monthCost", monthCostUsd);
            json.put("monthUnpriced", monthUnpricedRequests);
            json.put("monthUnreported", monthUnreportedRequests);
            json.put("builtInDay", builtInDay);
            json.put("builtInCount", builtInCount);
            json.put("lastIn", lastInputTokens == null ? JSONObject.NULL : lastInputTokens);
            json.put("lastOut", lastOutputTokens == null ? JSONObject.NULL : lastOutputTokens);
            json.put("lastModel", lastModel == null ? JSONObject.NULL : lastModel);
            JSONObject share = new JSONObject();
            for (Map.Entry<String, Set<String>> entry : sharing.entrySet()) {
                share.put(entry.getKey(), new JSONArray(entry.getValue()));
            }
            json.put("sharing", share);
            JSONObject since = new JSONObject();
            for (Map.Entry<String, Long> entry : sharingSince.entrySet()) {
                since.put(entry.getKey(), entry.getValue());
            }
            json.put("sharingSince", since);
            return json.toString();
        } catch (Exception impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    public static AiState fromJson(String text) {
        AiState state = new AiState();
        if (text == null || text.isEmpty()) {
            return state;
        }
        try {
            JSONObject json = new JSONObject(text);
            state.mode = "OWN".equals(json.optString("mode")) ? Mode.OWN : Mode.BUILT_IN;
            state.provider = AiProviderType.fromName(string(json, "provider"));
            if (state.provider == AiProviderType.BUILT_IN) {
                state.provider = null;
            }
            state.model = string(json, "model");
            state.baseUrl = string(json, "baseUrl");
            state.fallbackEnabled = json.optBoolean("fallbackEnabled");
            state.fallbackConsented = json.optBoolean("fallbackConsented");
            try {
                state.status = Status.valueOf(json.optString("status", "NOT_SET_UP"));
            } catch (IllegalArgumentException unknown) {
                state.status = Status.NOT_SET_UP;
            }
            state.statusDetail = string(json, "statusDetail");
            state.statusAtMillis = json.optLong("statusAt");
            state.pausedUntilMillis = json.optLong("pausedUntil");
            state.budgetUsd = json.optDouble("budgetUsd", 0);
            state.monthlyTokenLimit = json.optLong("tokenLimit");
            state.priceInPerMillion = json.optDouble("priceIn", 0);
            state.priceOutPerMillion = json.optDouble("priceOut", 0);
            state.usageMonth = string(json, "usageMonth");
            state.monthInputTokens = json.optLong("monthIn");
            state.monthOutputTokens = json.optLong("monthOut");
            state.monthRequests = json.optInt("monthRequests");
            state.monthCostUsd = json.optDouble("monthCost", 0);
            state.monthUnpricedRequests = json.optInt("monthUnpriced");
            state.monthUnreportedRequests = json.optInt("monthUnreported");
            state.builtInDay = json.optLong("builtInDay");
            state.builtInCount = json.optInt("builtInCount");
            state.lastInputTokens = json.isNull("lastIn") || !json.has("lastIn") ? null : json.optInt("lastIn");
            state.lastOutputTokens = json.isNull("lastOut") || !json.has("lastOut") ? null : json.optInt("lastOut");
            state.lastModel = string(json, "lastModel");
            JSONObject share = json.optJSONObject("sharing");
            if (share != null) {
                Iterator<String> keys = share.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    JSONArray names = share.optJSONArray(key);
                    Set<String> set = new TreeSet<>();
                    for (int i = 0; names != null && i < names.length(); i++) {
                        set.add(names.optString(i));
                    }
                    state.sharing.put(key, set);
                }
            }
            JSONObject since = json.optJSONObject("sharingSince");
            if (since != null) {
                Iterator<String> keys = since.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    state.sharingSince.put(key, since.optLong(key));
                }
            }
            // A fallback can never be on without the user's agreement.
            state.fallbackEnabled = state.fallbackEnabled && state.fallbackConsented;
        } catch (Exception broken) {
            return new AiState();
        }
        return state;
    }

    private static String string(JSONObject json, String key) {
        return json.isNull(key) ? null : json.optString(key, null);
    }
}
