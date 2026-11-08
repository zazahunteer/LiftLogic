package com.liftlogic.app.core.body;

import java.util.HashMap;
import java.util.Map;

/** The copy of a typed measurement in the account of the user. */
public final class MeasurementCopy {

    private MeasurementCopy() {
    }

    /**
     * A deleted measurement leaves only its mark for the other phones. The number itself is erased. It is
     * zero and not missing, because older versions of the app do not understand a copy without a number.
     */
    public static Map<String, Object> of(Measurement m, boolean deleted) {
        Map<String, Object> copy = new HashMap<>();
        copy.put("metric", m.metric.name());
        copy.put("side", m.side);
        copy.put("value", deleted ? 0.0 : m.value);
        copy.put("takenAt", m.takenAtMillis);
        copy.put("zone", m.zoneId);
        copy.put("localDay", m.localDay);
        copy.put("modified", m.modifiedMillis);
        copy.put("deleted", deleted);
        // The note is the user's own text and stays on the phone.
        return copy;
    }
}
