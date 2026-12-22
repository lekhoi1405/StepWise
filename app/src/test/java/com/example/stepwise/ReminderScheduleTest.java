package com.example.stepwise;

import static org.junit.Assert.*;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.concurrent.TimeUnit;
import org.junit.Test;

public class ReminderScheduleTest {
    @Test public void calculatesNextChosenTimeInVietnam() {
        ZoneId zone = ZoneId.of("Asia/Ho_Chi_Minh");
        ZonedDateTime morning = ZonedDateTime.of(2026, 12, 31, 7, 30, 0, 0, zone);
        assertEquals(TimeUnit.MINUTES.toMillis(30), ReminderSchedule.delayMillis(morning, 8, 0));
        assertEquals(TimeUnit.HOURS.toMillis(24), ReminderSchedule.delayMillis(morning, 7, 30));
        assertEquals(TimeUnit.HOURS.toMillis(23), ReminderSchedule.delayMillis(morning, 6, 30));
    }
}
