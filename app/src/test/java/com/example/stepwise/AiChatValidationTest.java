package com.example.stepwise;

import static org.junit.Assert.*;
import org.junit.Test;

public class AiChatValidationTest {
    @Test public void acceptsOnlyFinitePositiveGoalWithKnownUnits() {
        assertTrue(AiChatValidation.goal("steps", 5250));
        assertTrue(AiChatValidation.goal("distance", 2.5));
        assertFalse(AiChatValidation.goal("steps", 2.5));
        assertFalse(AiChatValidation.goal("distance", Double.NaN));
        assertFalse(AiChatValidation.goal("distance", Double.MAX_VALUE));
        assertFalse(AiChatValidation.goal("calories", 0));
        assertFalse(AiChatValidation.goal("unknown", 2));
        assertFalse(AiChatValidation.goal("steps", "5000"));
    }
    @Test public void doesNotSendObviousIdentifiers() {
        assertTrue(AiChatValidation.question("Tôi nên vận động như thế nào?"));
        assertFalse(AiChatValidation.question(" "));
        assertFalse(AiChatValidation.question("a@example.com"));
        assertFalse(AiChatValidation.question("abcdefghijklmnopqrstuvwxyz1234"));
    }
}
