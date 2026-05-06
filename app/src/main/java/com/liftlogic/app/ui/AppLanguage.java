package com.liftlogic.app.ui;

import android.content.Context;

import androidx.core.content.ContextCompat;

import com.liftlogic.app.R;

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
    private static volatile AppLanguage now = new AppLanguage(Locale.US, "kg", "lb", "cm", "in");

    private final Locale locale;
    private final Map<String, String> units = new ConcurrentHashMap<>();
    private final Map<String, DateTimeFormatter> dates = new ConcurrentHashMap<>();

    private AppLanguage(Locale locale, String kilograms, String pounds, String centimetres, String inches) {
        this.locale = locale;
        units.put("kg", kilograms);
        units.put("lb", pounds);
        units.put("cm", centimetres);
        units.put("in", inches);
    }

    /** A context for texts outside a screen. Before Android 13 a service does not know the chosen language. */
    public static Context use(Context context) {
        Context shown = ContextCompat.getContextForLanguage(context);
        Locale wanted = Locale.forLanguageTag(shown.getString(R.string.language_tag));
        if (!wanted.equals(now.locale)) {
            set(wanted, shown.getString(R.string.unit_kg), shown.getString(R.string.unit_lb),
                    shown.getString(R.string.unit_cm), shown.getString(R.string.unit_in));
        }
        return shown;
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

    private static boolean rightToLeft() {
        String language = now.locale.getLanguage();
        return "iw".equals(language) || "he".equals(language);
    }
}
