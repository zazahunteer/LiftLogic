package com.liftlogic.app.data.ai;

import com.liftlogic.app.core.model.Pounds;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Checks an answer against the packet it was given, outside the model.
 *
 * <ul>
 * <li>Evidence ids such as [lift-1] must exist in this request's evidence
 *     map; an unknown id is removed from the shown text and reported.</li>
 * <li>A number that is presented as an app statistic (kg, lb, kcal, g) must
 *     be one of the packet's numbers, or its conversion to pounds. Other
 *     numbers are reported, so the screen can say "not an app statistic".</li>
 * </ul>
 * Pure Java, tested on the computer.
 */
public final class EvidenceCheck {

    private static final Pattern ID = Pattern.compile("\\[((?:lift|week|body|food|sleep|checkin)-\\d+)\\]");
    private static final Pattern STAT = Pattern.compile("(\\d+(?:[.,]\\d+)?)\\s?(kg|lb|lbs|kcal|g)\\b");

    /** The answer as it may be shown, and what was wrong with it. */
    public static final class Result {
        public final String text;
        public final List<String> unknownIds;
        public final List<String> unsupportedNumbers;
        /** The known ids the answer cited, in order; the screen links them to the records. */
        public final List<String> citedIds;

        Result(String text, List<String> unknownIds, List<String> unsupportedNumbers, List<String> citedIds) {
            this.text = text;
            this.unknownIds = unknownIds;
            this.unsupportedNumbers = unsupportedNumbers;
            this.citedIds = citedIds;
        }

        public boolean clean() {
            return unknownIds.isEmpty() && unsupportedNumbers.isEmpty();
        }
    }

    private EvidenceCheck() {
    }

    public static Result check(String answer, Map<String, CoachPacket.Evidence> evidence) {
        List<String> unknown = new ArrayList<>();
        List<String> cited = new ArrayList<>();
        StringBuffer kept = new StringBuffer();
        Matcher ids = ID.matcher(answer);
        while (ids.find()) {
            String id = ids.group(1);
            if (evidence.containsKey(id)) {
                if (!cited.contains(id)) {
                    cited.add(id);
                }
                ids.appendReplacement(kept, Matcher.quoteReplacement(ids.group()));
            } else {
                unknown.add(id);
                ids.appendReplacement(kept, "");
            }
        }
        ids.appendTail(kept);
        String text = kept.toString().replaceAll(" {2,}", " ").trim();

        List<Double> known = new ArrayList<>();
        List<Double> converted = new ArrayList<>();
        for (CoachPacket.Evidence item : evidence.values()) {
            for (Double value : item.values) {
                known.add(value);
                converted.add(value * Pounds.PER_KILOGRAM);
            }
        }
        List<String> unsupported = new ArrayList<>();
        Matcher stats = STAT.matcher(text);
        while (stats.find()) {
            double value = Double.parseDouble(stats.group(1).replace(',', '.'));
            boolean found = false;
            for (Double candidate : known) {
                // A change may be written without its sign ("2.5 kg more").
                found |= Math.abs(Math.abs(candidate) - value) <= 0.051;
            }
            for (Double candidate : converted) {
                // Pounds are converted by the model and may be rounded to a whole number.
                found |= Math.abs(Math.abs(candidate) - value) <= 0.51;
            }
            if (!found) {
                unsupported.add(stats.group());
            }
        }
        return new Result(text, unknown, unsupported, cited);
    }
}
