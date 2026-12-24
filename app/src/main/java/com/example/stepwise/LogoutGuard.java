package com.example.stepwise;

final class LogoutGuard {
    private LogoutGuard() {}
    static boolean pending(boolean exists, boolean running, String runId, String confirmedRunId) {
        return exists && (running || runId == null || !runId.equals(confirmedRunId));
    }
}
