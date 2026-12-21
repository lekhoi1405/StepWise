package com.example.stepwise;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

import org.junit.Test;

import java.time.Instant;

public class StepCounterLogicTest {
    @Test
    public void firstObservationOnlySetsBaseline() {
        StepCounterLogic.Record r = StepCounterLogic.next(null, 12000);
        assertEquals(0, r.stepCount);
        r = StepCounterLogic.next(r, 12000);
        assertEquals(0, r.stepCount);
        r = StepCounterLogic.next(r, 12025);
        assertEquals(25, r.stepCount);
        assertEquals(12000, r.baseline);
    }

    @Test
    public void sameValueKeepsSameRecord() {
        StepCounterLogic.Record r = StepCounterLogic.next(null, 500);
        assertSame(r, StepCounterLogic.next(r, 500));
    }

    @Test
    public void countKeepsGrowingAcrossObservations() {
        StepCounterLogic.Record r = StepCounterLogic.next(null, 1000);
        r = StepCounterLogic.next(r, 1100);
        r = StepCounterLogic.next(r, 1350);
        assertEquals(350, r.stepCount);
    }

    @Test
    public void rebootKeepsCountAndContinues() {
        StepCounterLogic.Record saved = new StepCounterLogic.Record(40, 12000);
        StepCounterLogic.Record r = StepCounterLogic.next(saved, 10);
        assertEquals(50, r.stepCount);
        r = StepCounterLogic.next(r, 25);
        assertEquals(65, r.stepCount);
        // Khởi động lại lần nữa
        r = StepCounterLogic.next(r, 5);
        assertEquals(70, r.stepCount);
    }

    @Test
    public void negativeSensorValueIsIgnored() {
        assertNull(StepCounterLogic.next(null, -1));
        StepCounterLogic.Record r = StepCounterLogic.next(null, 100);
        assertSame(r, StepCounterLogic.next(r, -5));
    }

    @Test
    public void dayKeyUsesVietnamTime() {
        // 17:30 UTC ngày 21/12 là 00:30 ngày 22/12 ở Việt Nam
        assertEquals("2026-12-22",
                StepCounterLogic.dayKey(Instant.parse("2026-12-21T17:30:00Z").toEpochMilli()));
        assertEquals("2026-12-21",
                StepCounterLogic.dayKey(Instant.parse("2026-12-21T16:59:59Z").toEpochMilli()));
    }
}
