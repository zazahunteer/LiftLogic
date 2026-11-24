package com.liftlogic.app.data.ai;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

/**
 * What may leave the phone for an AI provider, decided in code and not in
 * the prompt.
 *
 * <ul>
 * <li>Scopes: on-device use (local insights, everything the user enabled),
 *     external use (only categories the user approved for one named
 *     recipient), and the account that owns the data (the server copy of the
 *     user's own records, which no AI request reads from).</li>
 * <li>Data read from Health Connect, and anything calculated from it (a
 *     readiness score, a sleep baseline, an imported food total, a scale
 *     trend), is on-device only in this release. Mixing it with typed data,
 *     paraphrasing it or routing it through the app's own backend does not
 *     change that. Reading permission, an own API key or a passing
 *     "Test connection" is not an authorization to send it.</li>
 * <li>An approval belongs to one recipient. A new provider, or another
 *     address of a custom provider, starts with nothing approved.</li>
 * <li>Never sent automatically: raw records, free-text notes, precise ids,
 *     keys, and the details of symptoms. The app's reviewed safety guidance
 *     runs on the phone; the model only learns that it is active.</li>
 * </ul>
 */
public final class SharePolicy {

    /**
     * Health Connect data and anything derived from it may go to an external AI.
     * False for this release: the distribution policy and the providers' terms
     * for that use were not established. Changing it needs that review first.
     */
    public static final boolean HEALTH_CONNECT_EXTERNAL = false;

    /** Data the user can approve for a named recipient. All of it is first-party (typed in LiftLogic). */
    public enum Category {
        /** Completed LiftLogic sets, the program, goals and weekly training totals. */
        TRAINING,
        /** Today's typed check-in answers (energy, fatigue, stress, sore muscle groups); no notes, no symptoms. */
        CHECK_IN,
        /** Body measurements typed in LiftLogic: the weekly weight comparison and the latest tape values. */
        MANUAL_BODY,
        /** Food totals typed in LiftLogic and their completeness. */
        MANUAL_FOOD,
        /** Sleep length typed in LiftLogic. */
        MANUAL_SLEEP
    }

    /** Local-only kinds, named in the on-device preview but never in a request. */
    public enum DeviceCategory { WATCH_SLEEP, RESTING_METRICS, IMPORTED_FOOD, SCALE_READINGS, READINESS_SCORE }

    private SharePolicy() {
    }

    /** One recipient: the company, and for a custom provider also its address. The model does not matter. */
    public static String recipientKey(AiProviderType type, String baseUrl) {
        if (type == null) {
            return "NONE";
        }
        if (type == AiProviderType.CUSTOM) {
            String host = baseUrl == null ? "" : baseUrl.trim().toLowerCase(Locale.ROOT);
            return "CUSTOM:" + host;
        }
        return type.name();
    }

    public static String builtInKey() {
        return AiProviderType.BUILT_IN.name();
    }

    public static Set<Category> none() {
        return EnumSet.noneOf(Category.class);
    }

    public static Set<Category> parse(Iterable<String> names) {
        Set<Category> result = none();
        for (String name : names) {
            try {
                result.add(Category.valueOf(name));
            } catch (IllegalArgumentException unknown) {
                // a category of a newer version is ignored, never widened
            }
        }
        return result;
    }
}
