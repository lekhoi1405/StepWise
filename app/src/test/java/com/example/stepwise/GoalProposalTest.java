package com.example.stepwise;
import static org.junit.Assert.*;
import org.junit.Test;

public class GoalProposalTest {
    @Test public void convertsUnitsAndRejectsInvalidFields() {
        GoalProposal km = GoalProposal.fromAi("distance", "daily", 2.5);
        assertNotNull(km);
        assertEquals(2500, km.target, 0.0001);
        assertEquals(2.5, km.displayValue(false), 0.0001);
        assertEquals(2500 / 1609.344, km.displayValue(true), 0.0001);
        assertNotNull(GoalProposal.fromAi("steps", "weekly", 5000));
        assertNull(GoalProposal.fromAi("steps", "daily", 2.5));
        assertNull(GoalProposal.fromAi("distance", "month", 3));
        assertNull(GoalProposal.fromAi("distance", "weekly", Double.NaN));
        assertNull(GoalProposal.fromAi("calories", "daily", "500"));
    }

    @Test public void validatesAiUnitsAndPositiveValues() {
        assertNotNull(GoalProposal.fromAi("steps", "daily", "steps", 3000));
        assertEquals(2500, GoalProposal.fromAi("distance", "weekly", "km", 2.5).target, 0.001);
        assertNotNull(GoalProposal.fromAi("calories", "daily", "kcal", 400));
        assertNull(GoalProposal.fromAi("steps", "daily", "km", 3000));
        assertNull(GoalProposal.fromAi("distance", "daily", "m", 2500));
        assertNull(GoalProposal.fromAi("calories", "daily", "kcal", 0));
        assertNull(GoalProposal.fromAi("calories", "daily", "kcal", -1));
        assertNull(GoalProposal.fromAi("steps", "daily", "steps", "3000"));
    }
}
