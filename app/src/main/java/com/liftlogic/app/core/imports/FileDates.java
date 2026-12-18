package com.liftlogic.app.core.imports;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The dates and lengths of other apps. A date that can be read in two ways is not read at all. */
final class FileDates {
    private static final Pattern SLASHES = Pattern.compile("(\\d{1,2})/(\\d{1,2})/\\d{4}.*");
    private static final Pattern PART = Pattern.compile("(\\d+)\\s*(h|m|s)");
    private static final String DAY_FIRST = "d/M/uuuu";
    private static final String MONTH_FIRST = "M/d/uuuu";

    private final List<DateTimeFormatter> withTime = new ArrayList<>();
    private final List<DateTimeFormatter> dayOnly = new ArrayList<>();

    /** @param texts all dates of the file: together they show whether the day or the month comes first */
    FileDates(List<String> texts) {
        String slashes = orderOfSlashes(texts);
        for (String day : new String[]{"uuuu-M-d", "d MMM uuuu", "MMM d uuuu", "d.M.uuuu", slashes}) {
            if (day != null) {
                dayOnly.add(format(day));
                withTime.add(format(day + " H:mm[:ss]"));
                withTime.add(format(day + " h:mm[:ss] a"));
            }
        }
    }

    private static DateTimeFormatter format(String pattern) {
        return new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(pattern).toFormatter(Locale.ENGLISH);
    }

    private static String orderOfSlashes(List<String> texts) {
        boolean dayFirst = false;
        boolean monthFirst = false;
        for (String text : texts) {
            Matcher matcher = SLASHES.matcher(text);
            if (matcher.matches()) {
                dayFirst |= Integer.parseInt(matcher.group(1)) > 12;
                monthFirst |= Integer.parseInt(matcher.group(2)) > 12;
            }
        }
        return dayFirst == monthFirst ? null : dayFirst ? DAY_FIRST : MONTH_FIRST;
    }

    /** "2020-12-30 18:51:52", "28 Mar 2025, 17:29" and the like, or null. */
    LocalDateTime dateTime(String text) {
        String clean = clean(text);
        for (DateTimeFormatter format : withTime) {
            try {
                return LocalDateTime.parse(clean, format);
            } catch (DateTimeException other) {
                // The next format may fit.
            }
        }
        return null;
    }

    LocalDate day(String text) {
        String clean = clean(text);
        for (DateTimeFormatter format : dayOnly) {
            try {
                return LocalDate.parse(clean, format);
            } catch (DateTimeException other) {
                // The next format may fit.
            }
        }
        return null;
    }

    private static String clean(String text) {
        return text.replace(",", "").replaceAll("(\\d)T(\\d)", "$1 $2").replaceAll("[\\s\u202F\u00A0]+", " ").trim();
    }

    /** Seconds of "2h 38m", "42:15" (minutes and seconds), "1:02:30" or "3600". 0 when it is not known. */
    static int seconds(String text) {
        String clean = text.trim().toLowerCase(Locale.ROOT);
        if (clean.matches("\\d{1,6}")) {
            return Integer.parseInt(clean);
        }
        if (clean.matches("\\d{1,3}(:\\d{1,2}){1,2}")) {
            int total = 0;
            for (String part : clean.split(":")) {
                total = total * 60 + Integer.parseInt(part);
            }
            return total;
        }
        Matcher matcher = PART.matcher(clean);
        int total = 0;
        while (matcher.find() && matcher.group(1).length() < 6) {
            int size = "h".equals(matcher.group(2)) ? 3600 : "m".equals(matcher.group(2)) ? 60 : 1;
            total += Integer.parseInt(matcher.group(1)) * size;
        }
        return total;
    }
}
