package com.liftlogic.app.core.insight;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What the user taught the app about which insights to show, kept on the
 * phone per account. Every value is a plain counter or date, so "Reset" and
 * "Why am I seeing this?" can explain it.
 *
 * <ul>
 * <li>"Useful" raises a topic, "Less like this" lowers it and puts the
 *     insight away for a week, "Hide this topic" hides it until re-enabled.</li>
 * <li>An insight left unanswered stays for the day it appeared, then rests for
 *     {@link InsightRules#SNOOZE_IGNORED_DAYS} day; so it can't reappear at
 *     every launch.</li>
 * <li>Dismissing an insight never changes the measurement under it.</li>
 * </ul>
 */
public final class InsightPrefs {

    public enum Reason { IGNORED, DISMISSED, LESS_LIKE_THIS }

    public final Set<Insight.Topic> hidden = EnumSet.noneOf(Insight.Topic.class);
    public final Map<Insight.Topic, Integer> useful = new HashMap<>();
    public final Map<Insight.Topic, Integer> lessLike = new HashMap<>();
    /** Insight id to the day it was first shown and not yet answered. */
    public final Map<String, Long> shownOn = new HashMap<>();
    /** Insight id to the last day it stays away (inclusive), and why. */
    public final Map<String, Long> suppressedUntil = new HashMap<>();
    public final Map<String, Reason> suppressedReason = new HashMap<>();

    /** Unanswered insights of earlier days rest now. Call once per evaluation. */
    public void expireIgnored(long today) {
        List<String> old = new ArrayList<>();
        for (Map.Entry<String, Long> entry : shownOn.entrySet()) {
            if (entry.getValue() < today) {
                old.add(entry.getKey());
            }
        }
        for (String id : old) {
            long until = shownOn.remove(id) + InsightRules.SNOOZE_IGNORED_DAYS;
            if (until >= today) {
                suppress(id, until, Reason.IGNORED);
            }
        }
    }

    /** True when the user never hid, rated or put away an insight, so there is nothing to reset. */
    public boolean isUntouched() {
        return hidden.isEmpty() && useful.isEmpty() && lessLike.isEmpty()
                && !suppressedReason.containsValue(Reason.DISMISSED);
    }

    public boolean suppressed(String id, long today) {
        Long until = suppressedUntil.get(id);
        return until != null && today <= until;
    }

    public void markShown(String id, long today) {
        if (!shownOn.containsKey(id)) {
            shownOn.put(id, today);
        }
    }

    /** The user used the insight's action or said "Useful": it is answered. */
    public void markUseful(Insight.Topic topic, String id) {
        useful.put(topic, count(useful, topic) + 1);
        shownOn.remove(id);
    }

    public void dismiss(String id, long today) {
        shownOn.remove(id);
        suppress(id, today + InsightRules.SNOOZE_DISMISSED_DAYS, Reason.DISMISSED);
    }

    public void lessLikeThis(Insight.Topic topic, String id, long today) {
        lessLike.put(topic, count(lessLike, topic) + 1);
        shownOn.remove(id);
        suppress(id, today + InsightRules.SNOOZE_DISMISSED_DAYS, Reason.LESS_LIKE_THIS);
    }

    public void hide(Insight.Topic topic) {
        hidden.add(topic);
    }

    public void show(Insight.Topic topic) {
        hidden.remove(topic);
    }

    public void reset() {
        hidden.clear();
        useful.clear();
        lessLike.clear();
        shownOn.clear();
        suppressedUntil.clear();
        suppressedReason.clear();
    }

    /** 1.0 by default; each "Useful" adds a quarter (up to 2x), each "Less like this" halves. */
    public double weight(Insight.Topic topic) {
        double up = Math.min(2.0, 1.0 + 0.25 * count(useful, topic));
        return up * Math.pow(0.5, count(lessLike, topic));
    }

    private void suppress(String id, long until, Reason reason) {
        Long current = suppressedUntil.get(id);
        if (current == null || until > current) {
            suppressedUntil.put(id, until);
            suppressedReason.put(id, reason);
        }
    }

    private static int count(Map<Insight.Topic, Integer> map, Insight.Topic topic) {
        Integer value = map.get(topic);
        return value == null ? 0 : value;
    }
}
