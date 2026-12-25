package com.example.stepwise;

import static org.junit.Assert.*;
import android.content.Context;
import android.os.SystemClock;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Dữ liệu trống và số 0 được kiểm tra riêng trên Firebase Emulator. */
@RunWith(AndroidJUnit4.class)
public class MissingDataUiEmulatorTest {
    @Test public void hidesMissingMetricsButShowsZeroAndRecordedRun() throws Exception {
        Assume.assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("stepwiseAuthEmulator")));
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        if (!FirebaseApp.getApps(context).isEmpty()) FirebaseApp.getInstance().delete();
        FirebaseApp app = FirebaseApp.initializeApp(context, new FirebaseOptions.Builder()
                .setApplicationId("1:123456789:android:missing-fixture").setApiKey("fixture-key")
                .setProjectId("demo-stepwise").setDatabaseUrl("https://demo-stepwise.firebaseio.com").build());
        FirebaseAuth auth = FirebaseAuth.getInstance(app);
        auth.useEmulator("127.0.0.1", 9099);
        FirebaseDatabase.getInstance(app).useEmulator("127.0.0.1", 9000);
        String uid = Tasks.await(auth.signInAnonymously(), 20, TimeUnit.SECONDS).getUser().getUid();
        DatabaseReference root = UserDatabase.userRoot(auth, uid);
        Map<String, Object> profile = new HashMap<>();
        profile.put("displayName", "Fixture"); profile.put("activityLevel", "low");
        Tasks.await(root.child("profile").setValue(profile), 20, TimeUnit.SECONDS);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            waitFor(scenario, activity -> activity.findViewById(R.id.dash_set_goal).isEnabled());
            scenario.onActivity(activity -> {
                assertEquals(View.GONE, activity.findViewById(R.id.dash_distance).getVisibility());
                assertEquals(View.GONE, activity.findViewById(R.id.dash_calories_group).getVisibility());
                assertEquals(View.GONE, activity.findViewById(R.id.dash_week_heading).getVisibility());
            });
            String day = java.time.LocalDate.now(GoalHistory.ZONE).toString();
            Tasks.await(root.child("steps").child(day).child("stepCount").setValue(0), 20, TimeUnit.SECONDS);
            waitFor(scenario, activity -> ((LinearLayout) activity.findViewById(R.id.dash_week_rows)).getChildCount() == 1);
            scenario.onActivity(activity -> {
                TextView steps = activity.findViewById(R.id.dash_progress_text);
                assertTrue(steps.getText().toString().contains("0"));
                assertEquals(View.VISIBLE, activity.findViewById(R.id.dash_week_heading).getVisibility());
            });
            Map<String, Object> run = new HashMap<>();
            run.put("status", "finished"); run.put("startedAt", System.currentTimeMillis());
            run.put("distanceMeters", 1200); run.put("activeSeconds", 600);
            Tasks.await(root.child("runs").child("fixture-run").setValue(run), 20, TimeUnit.SECONDS);
            waitFor(scenario, activity -> activity.findViewById(R.id.dash_distance).getVisibility() == View.VISIBLE);
            scenario.onActivity(activity -> assertEquals(View.GONE,
                    activity.findViewById(R.id.dash_calories_group).getVisibility()));
        } finally {
            auth.signOut();
            app.delete();
        }
    }

    private void waitFor(ActivityScenario<MainActivity> scenario, Predicate<MainActivity> predicate) {
        long deadline = SystemClock.uptimeMillis() + 30000;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicBoolean matches = new AtomicBoolean();
            scenario.onActivity(activity -> matches.set(predicate.test(activity)));
            if (matches.get()) return;
            SystemClock.sleep(200);
        }
        fail("Dashboard fixture did not reach expected state");
    }
}
