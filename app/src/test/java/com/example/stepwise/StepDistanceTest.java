package com.example.stepwise;
import static org.junit.Assert.*;
import org.junit.Test;

public class StepDistanceTest {
    @Test public void estimatesOnlyKnownObservedSteps() {
        assertEquals(4200, StepDistance.estimate(6000d, 0.7), 0.000001);
        assertEquals(0, StepDistance.estimate(0d, 0.7), 0.000001);
        assertNull(StepDistance.estimate(null, 0.7));
        assertNull(StepDistance.estimate(6000d, null));
        assertNull(StepDistance.estimate(2.5, 0.7));
        assertNull(StepDistance.estimate(5d, Double.NaN));
        assertNull(StepDistance.estimate(Double.MAX_VALUE, 2d));
    }
}
