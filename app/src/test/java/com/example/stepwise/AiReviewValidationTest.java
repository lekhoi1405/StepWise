package com.example.stepwise;

import static org.junit.Assert.*;
import org.junit.Test;

public class AiReviewValidationTest {
    @Test public void missingAndInvalidStepsAreNotZero() {
        assertFalse(AiReviewValidation.validSteps(null));
        assertFalse(AiReviewValidation.validSteps(-1));
        assertFalse(AiReviewValidation.validSteps(Double.NaN));
        assertFalse(AiReviewValidation.validSteps(1.5));
        assertTrue(AiReviewValidation.validSteps(0));
        assertTrue(AiReviewValidation.validSteps(5000));
    }
    @Test public void validatesTextLengthAndRejectsNumericClaims() {
        assertFalse(AiReviewValidation.validText(null));
        assertFalse(AiReviewValidation.validText(" "));
        assertFalse(AiReviewValidation.validText("Bạn đã đi 5000 bước"));
        assertFalse(AiReviewValidation.validText("x".repeat(401)));
        assertTrue(AiReviewValidation.validText("Hãy duy trì vận động phù hợp."));
    }
}
