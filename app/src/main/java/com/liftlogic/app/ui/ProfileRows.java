package com.liftlogic.app.ui;

import android.widget.LinearLayout;

import com.liftlogic.app.R;
import com.liftlogic.app.data.AppData;

import java.util.Arrays;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

/** Rows that ask for one value of the profile, save it and draw the page again. */
final class ProfileRows {

    private ProfileRows() {
    }

    /** @param save gets an answer inside the range */
    static void number(PageActivity page, LinearLayout group, String title, String value, String question, String initial,
            double min, double max, DoubleConsumer save) {
        Rows.add(group, 0, title, null, value, () -> NumberDialog.ask(page, question, initial, min, max, number -> {
            save.accept(number);
            saved(page);
        }));
    }

    /**
     * A row whose value is one of the ids, shown with the label at the same place in the array.
     *
     * @param note explains the choice in the sheet, or 0
     */
    static void choice(PageActivity page, LinearLayout group, int title, int note, int labelArray, String[] ids,
            String value, Consumer<String> save) {
        String[] labels = page.getResources().getStringArray(labelArray);
        int index = Arrays.asList(ids).indexOf(value);
        String why = note == 0 ? null : page.getString(note);
        Rows.add(group, 0, page.getString(title), null, index < 0 ? page.getString(R.string.rd_not_set) : labels[index],
                () -> ChoiceSheet.show(page, page.getString(title), why, labels, null, index, 0, selected -> {
                    save.accept(ids[selected]);
                    saved(page);
                }));
    }

    private static void saved(PageActivity page) {
        AppData.get().saveProfile();
        page.redraw();
    }
}
