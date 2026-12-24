package com.example.stepwise;

import static org.junit.Assert.*;
import java.util.Locale;
import org.junit.Test;

public class StrideInputTest {
    @Test public void estimateAndParseLocalizedMeters() {
        assertEquals(0.7055, StrideInput.estimateMeters(170), 0.000001);
        assertEquals(0.7055, StrideInput.parse("0,7055", Locale.GERMANY), 0.000001);
        assertEquals(0.7055, StrideInput.parse("0.7055", Locale.US), 0.000001);
        assertNull(StrideInput.parse(" ", Locale.US));
    }
    @Test public void rejectsInvalidAndNonFinite() {
        assertThrows(IllegalArgumentException.class, () -> StrideInput.parse("0", Locale.US));
        assertThrows(IllegalArgumentException.class, () -> StrideInput.parse("-1", Locale.US));
        assertThrows(IllegalArgumentException.class, () -> StrideInput.parse("NaN", Locale.US));
        assertThrows(IllegalArgumentException.class, () -> StrideInput.parse("1e309", Locale.US));
        assertThrows(IllegalArgumentException.class, () -> StrideInput.parse("1,2", Locale.US));
    }
}
