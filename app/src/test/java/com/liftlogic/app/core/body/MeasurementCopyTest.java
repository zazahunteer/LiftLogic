package com.liftlogic.app.core.body;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import org.junit.Test;

import java.time.ZoneId;
import java.util.Map;

public class MeasurementCopyTest {
    private static final Measurement WEIGHT = Measurement.manual("m1", BodyMetric.WEIGHT, null, 82.5,
            1_766_620_800_000L, ZoneId.of("Asia/Jerusalem"));

    @Test
    public void theAccountGetsWhatWasTyped() {
        Map<String, Object> copy = MeasurementCopy.of(WEIGHT, false);
        assertEquals("WEIGHT", copy.get("metric"));
        assertEquals(82.5, copy.get("value"));
        assertEquals("Asia/Jerusalem", copy.get("zone"));
        assertEquals(false, copy.get("deleted"));
    }

    @Test
    public void theNoteStaysOnThePhone() {
        assertFalse(MeasurementCopy.of(WEIGHT, false).containsKey("note"));
    }

    @Test
    public void aDeletionIsNewerThanWhatTheOtherPhoneHas() {
        long saved = WEIGHT.modifiedMillis;
        assertEquals(saved + 60_000, MeasurementCopy.of(WEIGHT.deletedAt(saved + 60_000), true).get("modified"));
        assertEquals("the clock of this phone is behind", saved + 1, WEIGHT.deletedAt(saved - 60_000).modifiedMillis);
        assertEquals("Undo needs the measurement as it was", saved, WEIGHT.modifiedMillis);
    }

    @Test
    public void theNumberOfADeletedMeasurementIsErased() {
        Map<String, Object> copy = MeasurementCopy.of(WEIGHT, true);
        assertEquals(true, copy.get("deleted"));
        assertEquals("older versions skip a copy without a number", 0.0, copy.get("value"));
    }
}
