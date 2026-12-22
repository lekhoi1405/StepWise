package com.example.stepwise;

import static org.junit.Assert.*;
import java.time.LocalDate;
import org.junit.Test;

public class AiReviewInputTest {
    @Test public void onlyMatchingInputAvoidsNewRequest() {
        LocalDate day = LocalDate.of(2026, 12, 22);
        String saved = AiReviewInput.hash(day, 5250);
        assertTrue(AiReviewInput.unchanged(true, saved, AiReviewInput.hash(day, 5250)));
        assertFalse(AiReviewInput.unchanged(true, saved, AiReviewInput.hash(day, 5251)));
        assertFalse(AiReviewInput.unchanged(true, saved, AiReviewInput.hash(day.plusDays(1), 5250)));
        assertFalse(AiReviewInput.unchanged(false, saved, saved));
    }

    @Test public void legacyReviewWithoutHashIsNotAssumedUnchanged() {
        String current = AiReviewInput.hash(LocalDate.of(2026, 12, 22), 5250);
        assertFalse(AiReviewInput.unchanged(true, null, current));
        assertFalse(AiReviewInput.unchanged(true, "", current));
    }
}
