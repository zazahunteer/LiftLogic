package com.liftlogic.app.ui;

import android.content.Context;

import com.liftlogic.app.R;
import com.liftlogic.app.core.body.BodyMetric;
import com.liftlogic.app.core.body.BodyUnits;
import com.liftlogic.app.core.body.Measurement;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.data.AppData;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * The words and numbers of body measurements: names, values in the user's
 * units, and where a reading came from. One place, so Body, Today, Food and
 * the entry sheet always say the same thing.
 */
public final class BodyText {

    private static final String TIME = "HH:mm";
    private static final String SIGNED = "+0.0;-0.0";
    private static final String SIGNED_EXACT = "+0.00;-0.00";

    private BodyText() {
    }

    public static boolean pounds() {
        return WeightUnits.pounds();
    }

    public static boolean inches() {
        UserProfile profile = AppData.get().getProfile();
        return profile != null && profile.inches();
    }

    public static String name(Context c, BodyMetric metric) {
        switch (metric) {
            case WEIGHT:
                return c.getString(R.string.bx_m_weight);
            case WAIST:
                return c.getString(R.string.bx_m_waist);
            case HIPS:
                return c.getString(R.string.bx_m_hips);
            case CHEST:
                return c.getString(R.string.bx_m_chest);
            case NECK:
                return c.getString(R.string.bx_m_neck);
            case UPPER_ARM:
                return c.getString(R.string.bx_m_upper_arm);
            case FOREARM:
                return c.getString(R.string.bx_m_forearm);
            case THIGH:
                return c.getString(R.string.bx_m_thigh);
            case CALF:
                return c.getString(R.string.bx_m_calf);
            case BODY_FAT:
                return c.getString(R.string.bx_m_body_fat);
            default:
                return c.getString(R.string.bx_m_lean_mass);
        }
    }

    /** "Calf · Left", or the plain name. */
    public static String name(Context c, BodyMetric metric, String side) {
        if (side == null) {
            return name(c, metric);
        }
        return c.getString(R.string.bx_metric_side, name(c, metric),
                c.getString("L".equals(side) ? R.string.bx_left : R.string.bx_right));
    }

    public static String unit(BodyMetric metric) {
        return AppLanguage.unit(BodyUnits.unit(metric, pounds(), inches()));
    }

    /** "82.4 kg" in the user's units. */
    public static String value(Context c, BodyMetric metric, double internal) {
        return c.getString(R.string.bx_value_unit, number(metric, internal), unit(metric));
    }

    public static String number(BodyMetric metric, double internal) {
        return AppLanguage.number("0.0", BodyUnits.shown(metric, internal, pounds(), inches()));
    }

    /** A signed change: "+0.6 kg". */
    public static String change(Context c, BodyMetric metric, double internalChange) {
        double shown = BodyUnits.toDisplay(metric, internalChange, pounds(), inches());
        return AppLanguage.leftToRight(AppLanguage.number(SIGNED, shown)) + " " + unit(metric);
    }

    /** The speed of a change: "+0.25 kg a week". */
    static String weightPerWeek(Context c, double kilograms) {
        return c.getString(R.string.weight_trend_value,
                AppLanguage.leftToRight(AppLanguage.number(SIGNED_EXACT, WeightUnits.display(kilograms))), WeightUnits.unit());
    }

    /** Where a reading came from, in words. Never a colored dot alone. */
    public static String source(Context c, Measurement m) {
        switch (m.origin) {
            case HEALTH_CONNECT:
                String app = c.getString(R.string.bx_source_app, NutritionText.source(c, m.originPackage));
                return m.deviceEstimate ? app + " · " + c.getString(R.string.bx_device_estimate) : app;
            case LEGACY_DAY:
                return c.getString(R.string.bx_source_legacy);
            default:
                return m.deviceEstimate && m.metric == BodyMetric.BODY_FAT
                        ? c.getString(R.string.bx_source_manual) + " · " + c.getString(R.string.bx_device_estimate)
                        : c.getString(R.string.bx_source_manual);
        }
    }

    /** "Sun, 29 Nov · 07:12", or the date alone when the time is unknown. */
    public static String when(Context c, Measurement m) {
        String day = ProgressText.dayWithYear(m.localDay);
        if (!m.timeKnown) {
            return day;
        }
        ZoneId zone;
        try {
            zone = m.zoneId == null ? ZoneId.systemDefault() : ZoneId.of(m.zoneId);
        } catch (RuntimeException unknown) {
            zone = ZoneId.systemDefault();
        }
        return c.getString(R.string.bx_measured_at, day,
                AppLanguage.date(TIME).format(Instant.ofEpochMilli(m.takenAtMillis).atZone(zone)));
    }

    /** "7 h 05 min". */
    public static String duration(Context c, double minutes) {
        int total = (int) Math.round(minutes);
        return c.getString(R.string.bx_hours_minutes, total / 60, total % 60);
    }

    public static String day(long epochDay) {
        return ProgressText.dayWithYear(epochDay);
    }

    static LocalDate date(long epochDay) {
        return LocalDate.ofEpochDay(epochDay);
    }
}
