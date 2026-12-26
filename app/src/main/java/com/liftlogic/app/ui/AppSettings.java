package com.liftlogic.app.ui;

import android.content.Context;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.view.ViewCompat;

import com.liftlogic.app.R;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.ui.views.SegmentedView;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** The units and the language: two choices of the account, each on its own sheet. */
final class AppSettings {

    private AppSettings() {
    }

    /** "kg · cm", or both weights when training and body use different ones. */
    static String unitsInWords() {
        String training = WeightUnits.unit();
        String body = AppLanguage.unit(BodyText.pounds() ? "lb" : "kg");
        String size = AppLanguage.unit(BodyText.inches() ? "in" : "cm");
        return training.equals(body) ? training + " · " + size : training + " · " + body + " · " + size;
    }

    /** All units on one sheet. A tap changes the unit at once; saved numbers stay the same weight. */
    static void units(BaseActivity activity, Runnable changed) {
        LinearLayout sheet = PageUi.column(activity);
        int margin = activity.getResources().getDimensionPixelSize(R.dimen.screen_margin);
        sheet.setPadding(margin, 0, margin, margin);
        TextView heading = PageUi.text(activity, activity.getString(R.string.units_title), R.style.Text_CardTitle);
        ViewCompat.setAccessibilityHeading(heading, true);
        sheet.addView(heading);
        List<String> weights = Arrays.asList(AppLanguage.unit("kg"), AppLanguage.unit("lb"));
        Consumer<Boolean> training = pounds -> {
            AppData.get().getProfile().setUnits(pounds ? "lb" : "kg");
            AppData.get().saveProfile();
        };
        List<String> sizes = Arrays.asList(AppLanguage.unit("cm"), AppLanguage.unit("in"));
        addChoice(sheet, R.string.ux_units, weights, WeightUnits.pounds(), training, changed);
        addChoice(sheet, R.string.units_body_weight, weights, BodyText.pounds(),
                pounds -> setUnits(pounds, BodyText.inches()), changed);
        addChoice(sheet, R.string.units_body_size, sizes, BodyText.inches(),
                inches -> setUnits(BodyText.pounds(), inches), changed);
        sheet.addView(PageUi.text(activity, activity.getString(R.string.units_note), R.style.Text_Secondary));
        Sheets.show(activity, sheet, null);
    }

    private static void addChoice(LinearLayout sheet, int title, List<String> labels, boolean second,
            Consumer<Boolean> change, Runnable changed) {
        sheet.addView(PageUi.text(sheet.getContext(), sheet.getContext().getString(title), R.style.Text_Title));
        SegmentedView view = new SegmentedView(sheet.getContext());
        view.setOptions(labels);
        view.select(second ? 1 : 0);
        view.setListener(index -> {
            view.select(index);
            change.accept(index == 1);
            changed.run();
        });
        sheet.addView(view, new LinearLayout.LayoutParams(-1, -2));
    }

    static String languageName(Context context) {
        return languages(context)[languageNow(context)];
    }

    /** The first choice follows the phone, the others change only this app. */
    static void language(BaseActivity activity) {
        String[] tags = activity.getResources().getStringArray(R.array.language_tags);
        ChoiceSheet.show(activity, activity.getString(R.string.ux_language), null, languages(activity), null,
                languageNow(activity), 0, i -> AppLanguage.choose(activity, i == 0 ? "" : tags[i - 1]));
    }

    private static String[] languages(Context context) {
        String[] names = context.getResources().getStringArray(R.array.language_names);
        String[] options = new String[names.length + 1];
        options[0] = context.getString(R.string.language_phone);
        System.arraycopy(names, 0, options, 1, names.length);
        return options;
    }

    private static int languageNow(Context context) {
        String[] tags = context.getResources().getStringArray(R.array.language_tags);
        String chosen = Locale.forLanguageTag(AppLanguage.chosen()).getLanguage();
        for (int i = 0; i < tags.length; i++) {
            // Old Android writes Hebrew as "iw", so the languages are compared and not their letters.
            if (Locale.forLanguageTag(tags[i]).getLanguage().equals(chosen)) {
                return i + 1;
            }
        }
        return 0;
    }

    /** Switches the saved units of the profile. */
    static void setUnits(boolean pounds, boolean inches) {
        UserProfile profile = AppData.get().getProfile();
        if (profile == null) {
            return;
        }
        profile.setUnits(pounds ? "lb" : "KG");
        profile.setLengthUnits(inches ? "IN" : "CM");
        AppData.get().saveProfile();
    }
}
