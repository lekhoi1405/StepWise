package com.example.stepwise;

import java.time.Duration;
import java.time.ZonedDateTime;

final class ReminderSchedule {
    private ReminderSchedule() {}
    static long delayMillis(ZonedDateTime now, int hour, int minute) {
        if (hour < 0 || hour > 23 || minute < 0 || minute > 59)
            throw new IllegalArgumentException("Invalid time");
        ZonedDateTime next = now.withHour(hour).withMinute(minute).withSecond(0).withNano(0);
        if (!next.isAfter(now)) next = next.plusDays(1);
        return Duration.between(now, next).toMillis();
    }
}
