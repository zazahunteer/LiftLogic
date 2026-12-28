package com.liftlogic.app.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.model.Pounds;

import org.junit.After;
import org.junit.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;

public class FormatsTest {
    /** In a list of two years "Thu, 24 Dec" can be either of them. */
    @Test
    public void aDateOfAnotherYearSaysTheYear() {
        LocalDate thisYear = LocalDate.now().withDayOfYear(40);
        LocalDate lastYear = LocalDate.of(2023, 12, 24);
        assertEquals("Sun, 24 Dec 2023", Formats.day(lastYear.toEpochDay()));
        assertEquals("Sun, 24 Dec 2023", Formats.date(noon(lastYear)));
        assertEquals("Sun 24 Dec 2023, 12:00", Formats.dateTime(noon(lastYear)));
        assertEquals("9 Feb", Formats.day(thisYear.toEpochDay()).replaceAll("^\\w+, ", ""));
    }

    @After
    public void backToEnglish() {
        AppLanguage.set(Locale.US, "kg", "lb", "cm", "in");
    }

    @Test
    public void englishStaysAsItWas() {
        assertEquals("82.5", Formats.weight(82.5));
        assertEquals("80", Formats.weight(80));
        assertEquals("1,180", ProgressText.whole(1180));
        assertEquals("+0.6", AppLanguage.leftToRight(AppLanguage.number("+0.0;-0.0", 0.6)));
        assertEquals("kg", AppLanguage.unit("kg"));
    }

    @Test
    public void russianNumbersHaveACommaAndCanBeReadBack() {
        AppLanguage.set(Locale.forLanguageTag("ru-RU"), "кг", "фунт", "см", "дюйм");
        assertEquals("82,5", Formats.weight(82.5));
        assertEquals(82.5, Formats.number(Formats.weight(82.5), 0), 0);
        assertEquals(82.5, Formats.number("82.5", 0), 0);
        assertEquals("1 180", ProgressText.whole(1180).replace('\u00a0', ' ').replace('\u202f', ' '));
        assertEquals("вс, 24 дек. 2023", Formats.day(LocalDate.of(2023, 12, 24).toEpochDay()));
        assertEquals("кг", AppLanguage.unit("kg"));
        assertEquals("%", AppLanguage.unit("%"));
    }

    @Test
    public void hebrewKeepsASignInFrontOfItsNumber() {
        AppLanguage.set(Locale.forLanguageTag("he-IL"), "ק״ג", "ליב׳", "ס״מ", "אינץ׳");
        assertEquals("82.5", Formats.weight(82.5));
        assertEquals("\u2066+0.6\u2069", AppLanguage.leftToRight(AppLanguage.number("+0.0;-0.0", 0.6)));
        assertTrue(Formats.day(LocalDate.of(2023, 12, 24).toEpochDay()).contains("24 בדצמ"));
    }

    /** What a field shows is what was stored: an unchanged number must not move the weight. */
    @Test
    public void anUnchangedWeightKeepsItsStoredValueInEveryLanguage() {
        for (String tag : new String[]{"en-US", "ru-RU", "he-IL"}) {
            AppLanguage.set(Locale.forLanguageTag(tag), "kg", "lb", "cm", "in");
            double typed = Formats.number(Formats.weight(Pounds.fromKilograms(82.4)), 0);
            assertEquals(tag, 82.4, WeightUnits.fromInput(typed, 82.4, true), 0);
        }
    }

    private static long noon(LocalDate day) {
        return day.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }
}
