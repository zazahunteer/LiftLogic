package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.math.BigDecimal;

/** What people say between two sets, in English, Russian and Hebrew. */
public class VoiceSetParserTest {

    private static void heard(String spoken, String expected) {
        VoiceSetParser.Result result = VoiceSetParser.parse(spoken);
        assertNotNull(spoken, result);
        String weight = result.hasWeight ? new BigDecimal(String.valueOf(result.weight))
                .stripTrailingZeros().toPlainString() + (result.unit == VoiceSetParser.Unit.KILOGRAMS ? "kg"
                : result.unit == VoiceSetParser.Unit.POUNDS ? "lb" : "") : "-";
        assertEquals(spoken, expected, weight + " x " + (result.hasReps ? result.reps : "-"));
    }

    @Test
    public void theWordsDecideAndNotTheOrder() {
        heard("8 reps at 80 kilos", "80kg x 8");
        heard("80 kilos 8 reps", "80kg x 8");
        heard("8 reps 80", "80 x 8");
        heard("80 kilos 8", "80kg x 8");
        heard("8 at 80", "80 x 8");
        heard("8 with 80", "80 x 8");
        heard("80 by 8", "80 x 8");
        heard("80 for 8", "80 x 8");
        heard("80x8", "80 x 8");
        heard("80kg×8", "80kg x 8");
        heard("80 8", "80 x 8");
        heard("185 pounds for 5", "185lb x 5");
        heard("5 reps with 185 lbs", "185lb x 5");
        heard("10 times 60 kg", "60kg x 10");
        heard("60 times 10", "60 x 10");
    }

    @Test
    public void setsAreNotRepsAndNotWeight() {
        heard("3 sets of 8 at 80", "80 x 8");
        heard("80 kilos 3 sets 8 reps", "80kg x 8");
        heard("3 подхода по 8 раз 80 кг", "80kg x 8");
    }

    @Test
    public void fractions() {
        heard("82 and a half times 6", "82.5 x 6");
        heard("82.5 kg 6 reps", "82.5kg x 6");
        heard("62,5 x 10", "62.5 x 10");
        heard("eighty two point five by six", "82.5 x 6");
        heard("6 reps 82.5", "82.5 x 6");
        heard("6 82.5", "82.5 x 6");
    }

    @Test
    public void numbersInWords() {
        heard("eighty kilos eight reps", "80kg x 8");
        heard("eight reps at eighty kilos", "80kg x 8");
        heard("one hundred and twenty for five", "120 x 5");
        heard("a hundred by ten", "100 x 10");
        heard("two twenty five pounds for five", "225lb x 5");
        heard("sixty seven and a half kilos twelve reps", "67.5kg x 12");
        heard("twelve reps", "- x 12");
        // Said without a pause the two numbers sound like one. 88 reps are not likely.
        heard("eighty eight reps", "80 x 8");
    }

    @Test
    public void russian() {
        heard("80 кг на 8 раз", "80kg x 8");
        heard("8 раз по 80 кг", "80kg x 8");
        heard("восемь повторений восемьдесят килограмм", "80kg x 8");
        heard("восемьдесят на восемь", "80 x 8");
        heard("80 по 8", "80 x 8");
        heard("8 по 80", "80 x 8");
        heard("восемьдесят два с половиной кило шесть раз", "82.5kg x 6");
        heard("82 и 5 на 6", "82.5 x 6");
        heard("сто двадцать пять на три", "125 x 3");
        heard("сто восемь раз", "100 x 8");
        heard("двенадцать повторов", "- x 12");
        heard("80 и 5 раз", "80 x 5");
    }

    @Test
    public void hebrew() {
        heard("80 קילו 8 חזרות", "80kg x 8");
        heard("8 חזרות עם 80 ק\"ג", "80kg x 8");
        heard("שמונים קילו שמונה חזרות", "80kg x 8");
        heard("שמונה חזרות של שמונים קילו", "80kg x 8");
        heard("שמונים ושתיים וחצי קילו שש חזרות", "82.5kg x 6");
        heard("מאה עשרים על חמש", "120 x 5");
        heard("שתים עשרה חזרות", "- x 12");
        heard("80 כפול 8", "80 x 8");
    }

    @Test
    public void onlyOneNumber() {
        heard("12 reps", "- x 12");
        heard("12", "- x 12");
        heard("80 kilos", "80kg x -");
    }

    @Test
    public void nonsenseIsNotASet() {
        assertNull(VoiceSetParser.parse("hello"));
        assertNull(VoiceSetParser.parse(""));
        assertNull(VoiceSetParser.parse(null));
        assertNull("nobody does 6.5 reps", VoiceSetParser.parse("6.5 reps"));
        assertNull(VoiceSetParser.parse("0 reps"));
        assertNull(VoiceSetParser.parse("99999999999999999999 reps"));
        assertNull("two weights and no reps", VoiceSetParser.parse("80 kilos 90 kilos"));
    }
}
