package com.liftlogic.app.core.insight;

import com.liftlogic.app.core.nutrition.NutritionDay;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Builds day totals of food from imported meal records, one total per app.
 *
 * <ul>
 * <li>A record read twice (a retry, an overlapping read) is counted once: the
 *     key is the app plus the record id, never the value.</li>
 * <li>Each nutrient is added only from records that carry it. A day with
 *     energy but no protein has protein "unknown", not 0 g. A record that
 *     says 0 g is a real 0.</li>
 * <li>The days of two apps are kept apart; the caller uses one app per day
 *     (the user's chosen source), so a diary relayed by two writers is never
 *     added twice. Energy burned is a different record type and never comes here.</li>
 * </ul>
 * Pure Java, tested on the computer.
 */
public final class FoodReconciler {

    /** One imported meal or snack. Null means the record did not carry that nutrient. */
    public static final class Entry {
        public final String origin;
        public final String id;
        public final long startMillis;
        public final ZoneOffset startOffset;
        public final Double kcal;
        public final Double proteinG;
        public final Double carbsG;
        public final Double fatG;
        public final long modifiedMillis;

        public Entry(String origin, String id, long startMillis, ZoneOffset startOffset, Double kcal, Double proteinG,
                     Double carbsG, Double fatG, long modifiedMillis) {
            this.origin = origin;
            this.id = id;
            this.startMillis = startMillis;
            this.startOffset = startOffset;
            this.kcal = kcal;
            this.proteinG = proteinG;
            this.carbsG = carbsG;
            this.fatG = fatG;
            this.modifiedMillis = modifiedMillis;
        }
    }

    private FoodReconciler() {
    }

    /** @return app to (day to total). Totals carry the app as their source. */
    public static Map<String, Map<Long, NutritionDay>> totals(List<Entry> entries, ZoneId phoneZone) {
        Map<String, Map<Long, NutritionDay>> result = new HashMap<>();
        Set<String> seen = new HashSet<>();
        for (Entry entry : entries) {
            if (!seen.add(entry.origin + "|" + entry.id)) {
                continue;
            }
            ZoneId zone = entry.startOffset != null ? entry.startOffset : phoneZone;
            long day = Instant.ofEpochMilli(entry.startMillis).atZone(zone).toLocalDate().toEpochDay();
            Map<Long, NutritionDay> days = result.get(entry.origin);
            if (days == null) {
                days = new TreeMap<>();
                result.put(entry.origin, days);
            }
            NutritionDay total = days.get(day);
            if (total == null) {
                total = new NutritionDay();
                total.setSource(entry.origin);
                days.put(day, total);
            }
            if (entry.kcal != null) {
                total.setKcal(plus(total.getKcal(), entry.kcal));
            }
            if (entry.proteinG != null) {
                total.setProteinG(plus(total.getProteinG(), entry.proteinG));
            }
            if (entry.carbsG != null) {
                total.setCarbsG(plus(total.getCarbsG(), entry.carbsG));
            }
            if (entry.fatG != null) {
                total.setFatG(plus(total.getFatG(), entry.fatG));
            }
            total.setUpdatedAt(Math.max(total.getUpdatedAt(), entry.modifiedMillis));
        }
        return result;
    }

    private static Double plus(Double sum, double value) {
        return sum == null ? value : sum + value;
    }
}
