package com.liftlogic.app.core.engine;

import java.util.HashMap;
import java.util.Map;

/** The number words of English, Russian and Hebrew, and how they join into one number. */
final class SpokenNumbers {

    /** How a word joins the words before it. */
    enum Size { UNIT, TEEN, TENS, HUNDREDS, TIMES_HUNDRED }

    static final class Word {
        final int value;
        final Size size;

        private Word(int value, Size size) {
            this.value = value;
            this.size = size;
        }
    }

    private static final Map<String, Word> WORDS = new HashMap<>();

    static {
        // English
        list(1, 1, "one two three four five six seven eight nine");
        list(10, 1, "ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen");
        list(20, 10, "twenty thirty forty fifty sixty seventy eighty ninety");
        times("hundred");
        // Russian
        list(1, 1, "один два три четыре пять шесть семь восемь девять");
        list(1, 1, "одна две");
        list(10, 1, "десять одиннадцать двенадцать тринадцать четырнадцать пятнадцать шестнадцать семнадцать"
                + " восемнадцать девятнадцать");
        list(20, 10, "двадцать тридцать сорок пятьдесят шестьдесят семьдесят восемьдесят девяносто");
        list(100, 100, "сто двести триста четыреста пятьсот");
        // Hebrew, in both genders
        list(1, 1, "אחת שתיים שלוש ארבע חמש שש שבע שמונה תשע");
        list(1, 1, "אחד שניים שלושה ארבעה חמישה שישה שבעה");
        list(1, 1, "אחת שתים");
        list(2, 1, "שתי");
        list(2, 1, "שני");
        list(9, 1, "תשעה");
        list(10, 1, "עשר");
        list(10, 1, "עשרה");
        list(20, 10, "עשרים שלושים ארבעים חמישים שישים שבעים שמונים תשעים");
        list(100, 100, "מאה מאתיים");
        times("מאות");
    }

    private SpokenNumbers() {
    }

    private static void list(int first, int step, String words) {
        int value = first;
        for (String word : words.split(" ")) {
            WORDS.put(word, new Word(value, value < 10 ? Size.UNIT : value < 20 ? Size.TEEN
                    : value < 100 ? Size.TENS : Size.HUNDREDS));
            value += step;
        }
    }

    private static void times(String word) {
        WORDS.put(word, new Word(100, Size.TIMES_HUNDRED));
    }

    /** The word, or null when it is no number. A Hebrew "and" may be glued to the front of it. */
    static Word of(String token) {
        Word word = WORDS.get(token);
        return word != null || !token.startsWith("ו") ? word : WORDS.get(token.substring(1));
    }

    /**
     * Joins the next word to a number that is being read.
     *
     * @param total the number so far
     * @param last  the size of its last word
     * @return the new number, or -1 when the word starts another number
     */
    static int join(int total, Size last, Word next) {
        switch (next.size) {
            case TIMES_HUNDRED:
                return last == Size.UNIT && total < 10 ? total * 100 : -1;
            case HUNDREDS:
                return -1;
            case TENS:
                // In the gym "two twenty five" is 225.
                return last == Size.UNIT && total < 5 ? total * 100 + next.value
                        : last == Size.HUNDREDS || last == Size.TIMES_HUNDRED ? total + next.value : -1;
            case TEEN:
                // Hebrew says "two ten" for 12.
                return last == Size.UNIT && next.value == 10 && total % 100 < 10 ? total + 10
                        : last == Size.HUNDREDS || last == Size.TIMES_HUNDRED ? total + next.value : -1;
            default:
                return last == Size.UNIT || last == Size.TEEN ? -1 : total + next.value;
        }
    }
}
