package com.example.stepwise;

import static org.junit.Assert.*;
import org.junit.Test;

public class LogoutGuardTest {
    @Test public void blocksActiveAndUnconfirmedRuns() {
        assertFalse(LogoutGuard.pending(false, false, null, null));
        assertTrue(LogoutGuard.pending(true, true, "run", "run"));
        assertTrue(LogoutGuard.pending(true, false, "run", null));
        assertTrue(LogoutGuard.pending(true, false, "run", "other"));
        assertTrue(LogoutGuard.pending(true, false, null, null));
        assertFalse(LogoutGuard.pending(true, false, "run", "run"));
    }
}
