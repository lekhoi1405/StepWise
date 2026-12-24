package com.example.stepwise;

import static org.junit.Assert.assertNotNull;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Chỉ mở màn hình và kiểm tra view; không bắt đầu hoặc lưu buổi chạy. */
@RunWith(AndroidJUnit4.class)
public class TrackLayoutSmokeTest {
    @Test public void teammateLayoutHasRunControls() {
        try (ActivityScenario<TrackActivity> scenario = ActivityScenario.launch(TrackActivity.class)) {
            scenario.onActivity(activity -> {
                assertNotNull(activity.findViewById(R.id.track_toolbar));
                assertNotNull(activity.findViewById(R.id.track_toggle));
                assertNotNull(activity.findViewById(R.id.track_pause));
                assertNotNull(activity.findViewById(R.id.track_cancel));
                assertNotNull(activity.findViewById(R.id.track_retry_save));
            });
        }
    }
}
