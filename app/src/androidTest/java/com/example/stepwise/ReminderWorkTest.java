package com.example.stepwise;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeFalse;
import android.content.Context;
import android.os.SystemClock;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.work.WorkInfo;
import androidx.work.WorkManager;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class ReminderWorkTest {
    @Test public void fixtureScheduleCanBeCancelled() throws Exception {
        Context c = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assumeFalse(ReminderManager.hasConfiguration(c));
        ZonedDateTime future = ZonedDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusHours(12);
        String fixtureUid = "fixture_reminder_only";
        try {
            ReminderManager.schedule(c, fixtureUid, future.getHour(), future.getMinute())
                    .getResult().get(10, TimeUnit.SECONDS);
            assertTrue(ReminderManager.enabled(c, fixtureUid));
            List<WorkInfo> before = WorkManager.getInstance(c).getWorkInfosForUniqueWork(
                    ReminderManager.WORK).get(10, TimeUnit.SECONDS);
            assertFalse(before.isEmpty());
            assertTrue(before.stream().anyMatch(info -> info.getState() == WorkInfo.State.ENQUEUED));
        } finally {
            ReminderManager.cancel(c);
        }
        assertFalse(ReminderManager.hasConfiguration(c));
        boolean cancelled = false;
        for (int i = 0; i < 30 && !cancelled; i++) {
            List<WorkInfo> after = WorkManager.getInstance(c).getWorkInfosForUniqueWork(
                    ReminderManager.WORK).get(10, TimeUnit.SECONDS);
            cancelled = after.stream().anyMatch(info -> info.getState() == WorkInfo.State.CANCELLED)
                    && after.stream().noneMatch(info -> info.getState() == WorkInfo.State.ENQUEUED);
            if (!cancelled) SystemClock.sleep(100);
        }
        assertTrue(cancelled);
    }
}
