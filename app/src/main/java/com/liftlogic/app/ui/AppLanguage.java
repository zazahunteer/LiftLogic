package com.liftlogic.app.ui;

import android.content.Context;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.app.LocaleManagerCompat;
import androidx.core.content.ContextCompat;
import androidx.core.os.LocaleListCompat;

import com.liftlogic.app.R;
import com.liftlogic.app.background.NotificationHelper;
import com.liftlogic.app.core.engine.Week;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.DayOfWeek;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The language of the texts on the screen, for dates, numbers and units. It is the language of the resources
 * and not the one of the phone: a phone in French shows English texts, so the dates are English too.
 * <p>
 * Every screen and every service calls {@link #use} before it shows something.
 */
public final class AppLanguage {
    private static final char LEFT_TO_RIGHT = '\u2066';
    private static final char END = '\u2069';

    private static volatile AppLanguage now = new AppLanguage(Locale.US, "kg", "lb", "cm", "in");
    private static volatile Locale region = Locale.US;

    private final Locale locale;
    private final Map<String, String> units = new ConcurrentHashMap<>();
    private final Map<String, DateTimeFormatter> dates = new ConcurrentHashMap<>();
    private final Map<String, DecimalFormat> numbers = new ConcurrentHashMap<>();

    private AppLanguage(Locale locale, String kilograms, String pounds, String centimetres, String inches) {
        this.locale = locale;
        units.put("kg", kilograms);
        units.put("lb", pounds);
        units.put("cm", centimetres);
        units.put("in", inches);
    }

    /** The first day of a week where the user lives, as the phone says. It does not follow the language of the texts. */
    static DayOfWeek firstDay() {
        return Week.firstDay(region.getCountry().isEmpty() ? now.locale : region);
    }

    /** A context for texts outside a screen. Before Android 13 a service does not know the chosen language. */
    public static Context use(Context context) {
        Context shown = ContextCompat.getContextForLanguage(context);
        Locale phone = LocaleManagerCompat.getSystemLocales(context).get(0);
        region = phone == null ? Locale.US : phone;
        Locale wanted = Locale.forLanguageTag(shown.getString(R.string.language_tag));
        if (!wanted.equals(now.locale)) {
            set(wanted, shown.getString(R.string.unit_kg), shown.getString(R.string.unit_lb),
                    shown.getString(R.string.unit_cm), shown.getString(R.string.unit_in));
        }
        return shown;
    }

    /** The language chosen in the app, for example "ru", or empty when it follows the phone. */
    static String chosen() {
        return AppCompatDelegate.getApplicationLocales().toLanguageTags();
    }

    /** Changes the language of the app alone. The open screens are built again. */
    static void choose(Context context, String tag) {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag));
        // The names of the notification channels are kept by Android.
        NotificationHelper.createChannels(context.getApplicationContext());
    }

    static void set(Locale locale, String kilograms, String pounds, String centimetres, String inches) {
        now = new AppLanguage(locale, kilograms, pounds, centimetres, inches);
    }

    public static Locale locale() {
        return now.locale;
    }

    /** "kg" of core in the language of the screen. A sign like "%" is the same everywhere. */
    static String unit(String english) {
        String unit = now.units.get(english);
        return unit == null ? english : unit;
    }

    static DateTimeFormatter date(String pattern) {
        // "12 בנובמבר": in Hebrew a day and its month are joined by a letter.
        String local = rightToLeft() ? pattern.replace("d MMM", "d בMMM") : pattern;
        return now.dates.computeIfAbsent(local, text -> DateTimeFormatter.ofPattern(text, now.locale));
    }

    static String number(String pattern, double value) {
        return now.numbers.computeIfAbsent(pattern,
                text -> new DecimalFormat(text, DecimalFormatSymbols.getInstance(now.locale))).format(value);
    }

    /** "+0.6" and "8–12" keep their order inside a line that is read from right to left. */
    static String leftToRight(String numbers) {
        return rightToLeft() ? LEFT_TO_RIGHT + numbers + END : numbers;
    }

    /** The sign in front of a number that has its unit already: "+" and "2.5 kg". */
    static String sign(double change) {
        String sign = change > 0 ? "+" : change < 0 ? "−" : "";
        // Without the mark the sign goes to the wrong side of the number in Hebrew.
        return rightToLeft() && !sign.isEmpty() ? '\u200E' + sign : sign;
    }

    private static boolean rightToLeft() {
        String language = now.locale.getLanguage();
        return "iw".equals(language) || "he".equals(language);
    }
}
