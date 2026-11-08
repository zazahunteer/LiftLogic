package com.liftlogic.app.core.body;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * One body measurement as it happened: what, how much, when and who said so.
 *
 * The value is always in the internal unit of its {@link BodyMetric}. The
 * moment is kept as an instant plus the time zone of the phone at that
 * moment, so the local day of a weigh-in never moves when the user travels.
 *
 * The id is deterministic: an imported reading is "hc:{app}:{record id}", so
 * reading the same record twice changes one row and never makes a second one.
 * A reading typed by hand gets a new random id when the sheet opens, so a
 * second real 82.4 kg on the same day stays a second event. Rows are never
 * deduplicated by their value.
 */
public class Measurement {

    public enum Origin {
        /** Typed in LiftLogic. */
        MANUAL,
        /** Read from Health Connect; the app that wrote it is in {@link #originPackage}. */
        HEALTH_CONNECT,
        /** The weight saved in an older day document: a date is known, the time of day is not. */
        LEGACY_DAY
    }

    public String id;
    public BodyMetric metric;
    /** "L", "R" or null. */
    public String side;
    public double value;
    public long takenAtMillis;
    public String zoneId;
    /** The local calendar day of the measurement in {@link #zoneId}. */
    public long localDay;
    /** False when only the date is known (old day documents). */
    public boolean timeKnown = true;
    public Origin origin = Origin.MANUAL;
    /** For Health Connect: the package of the app that wrote the record. */
    public String originPackage;
    /** For Health Connect: the record id given by Health Connect. */
    public String sourceRecordId;
    /** For Health Connect: the last change time of the source record. For manual rows: the last edit. */
    public long modifiedMillis;
    /** A short note of the user; it stays on the phone and is never sent to an AI. */
    public String note;
    /** True for numbers a device estimates (body fat, lean mass), shown as "device estimate". */
    public boolean deviceEstimate;

    public Measurement() {
    }

    public static Measurement manual(String id, BodyMetric metric, String side, double value, long takenAtMillis,
                                     ZoneId zone) {
        Measurement m = new Measurement();
        m.id = id;
        m.metric = metric;
        m.side = metric.sided ? side : null;
        m.value = value;
        m.takenAtMillis = takenAtMillis;
        m.zoneId = zone.getId();
        m.localDay = Instant.ofEpochMilli(takenAtMillis).atZone(zone).toLocalDate().toEpochDay();
        m.origin = Origin.MANUAL;
        m.modifiedMillis = takenAtMillis;
        m.deviceEstimate = metric == BodyMetric.BODY_FAT || metric == BodyMetric.LEAN_MASS;
        return m;
    }

    public static Measurement imported(String packageName, String recordId, BodyMetric metric, double value,
                                       long takenAtMillis, ZoneId zoneAtMeasurement, long modifiedMillis) {
        Measurement m = new Measurement();
        m.id = importedId(packageName, recordId);
        m.metric = metric;
        m.value = value;
        m.takenAtMillis = takenAtMillis;
        m.zoneId = zoneAtMeasurement.getId();
        m.localDay = Instant.ofEpochMilli(takenAtMillis).atZone(zoneAtMeasurement).toLocalDate().toEpochDay();
        m.origin = Origin.HEALTH_CONNECT;
        m.originPackage = packageName;
        m.sourceRecordId = recordId;
        m.modifiedMillis = modifiedMillis;
        m.deviceEstimate = metric != BodyMetric.WEIGHT;
        return m;
    }

    /** The weight of an old day document: dated, without a time of day. */
    public static Measurement legacyDay(long epochDay, double kg, String zoneId) {
        Measurement m = new Measurement();
        m.id = "legacy:" + epochDay;
        m.metric = BodyMetric.WEIGHT;
        m.value = kg;
        ZoneId zone = zoneOrDefault(zoneId);
        m.zoneId = zone.getId();
        m.localDay = epochDay;
        // Noon keeps the instant inside the right day even across a time-zone change.
        m.takenAtMillis = LocalDate.ofEpochDay(epochDay).atTime(12, 0).atZone(zone).toInstant().toEpochMilli();
        m.timeKnown = false;
        m.origin = Origin.LEGACY_DAY;
        return m;
    }

    public static String importedId(String packageName, String recordId) {
        return "hc:" + packageName + ":" + recordId;
    }

    /** The series a value belongs to: the waist is one series, the left and right calf are two. */
    public String seriesKey() {
        return metric.name() + (side == null ? "" : ":" + side);
    }

    /** The name of the source used for "preferred source" rules: "manual", or the package. */
    public String sourceKey() {
        return origin == Origin.HEALTH_CONNECT ? originPackage : origin == Origin.MANUAL ? "manual" : "legacy";
    }

    public boolean isImported() {
        return origin == Origin.HEALTH_CONNECT;
    }

    public Measurement copy() {
        Measurement m = new Measurement();
        m.id = id;
        m.metric = metric;
        m.side = side;
        m.value = value;
        m.takenAtMillis = takenAtMillis;
        m.zoneId = zoneId;
        m.localDay = localDay;
        m.timeKnown = timeKnown;
        m.origin = origin;
        m.originPackage = originPackage;
        m.sourceRecordId = sourceRecordId;
        m.modifiedMillis = modifiedMillis;
        m.note = note;
        m.deviceEstimate = deviceEstimate;
        return m;
    }

    /**
     * What is left of a deleted measurement: the mark that it is gone. Another phone takes only a copy that
     * is newer than its own, so the mark has the time of the deletion, whatever the clocks of the phones say.
     */
    public Measurement deletedAt(long now) {
        Measurement mark = copy();
        mark.modifiedMillis = Math.max(now, modifiedMillis + 1);
        return mark;
    }

    static ZoneId zoneOrDefault(String zoneId) {
        try {
            return zoneId == null ? ZoneId.systemDefault() : ZoneId.of(zoneId);
        } catch (RuntimeException unknownZone) {
            return ZoneId.systemDefault();
        }
    }
}
