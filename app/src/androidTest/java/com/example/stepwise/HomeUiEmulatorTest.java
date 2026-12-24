package com.example.stepwise;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.matcher.ViewMatchers.withText;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Environment;
import android.os.SystemClock;
import android.view.View;
import android.widget.ScrollView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.FirebaseDatabase;
import java.io.File;
import java.io.FileOutputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Chỉ chạy khi được yêu cầu và kết nối hai Firebase Emulator cục bộ. */
@RunWith(AndroidJUnit4.class)
public class HomeUiEmulatorTest {
    @Test public void homeActionsAndScreenshot() throws Exception {
        assumeTrue("Requires local Firebase emulators", "true".equals(
                InstrumentationRegistry.getArguments().getString("stepwiseLocalFirebase")));
        Instrumentation ins = InstrumentationRegistry.getInstrumentation();
        Context context = ins.getTargetContext();
        if (!FirebaseApp.getApps(context).isEmpty()) FirebaseApp.getInstance().delete();
        FirebaseApp app = FirebaseApp.initializeApp(context, new FirebaseOptions.Builder()
                .setProjectId("demo-stepwise").setApplicationId("1:1234567890:android:1234567890abcdef")
                .setApiKey("demo-api-key").setDatabaseUrl("https://demo-stepwise-default-rtdb.firebaseio.com").build());
        FirebaseAuth auth = FirebaseAuth.getInstance(app);
        FirebaseDatabase db = FirebaseDatabase.getInstance(app);
        auth.useEmulator("127.0.0.1", 9099);
        db.useEmulator("127.0.0.1", 9000);
        String uid = Tasks.await(auth.createUserWithEmailAndPassword(
                UUID.randomUUID() + "@fixture.invalid", "LocalFixtureOnly"), 15, TimeUnit.SECONDS).getUser().getUid();
        Map<String, Object> profile = new HashMap<>();
        profile.put("displayName", "StepWise Demo"); profile.put("activityLevel", "low");
        com.google.firebase.database.DatabaseReference root = UserDatabase.userRoot(auth, uid);
        Tasks.await(root.child("profile").setValue(profile), 15, TimeUnit.SECONDS);
        String today = java.time.LocalDate.now(GoalHistory.ZONE).toString();
        Tasks.await(root.child("steps").child(today).child("stepCount").setValue(3250), 15, TimeUnit.SECONDS);
        Map<String, Object> run = new HashMap<>();
        run.put("status", "finished"); run.put("startedAt", System.currentTimeMillis());
        run.put("activeSeconds", 1200); run.put("distanceMeters", 2400); run.put("stepCount", 2600);
        Map<String, Double> pointA = new HashMap<>(); pointA.put("lat", 0.0); pointA.put("lng", 0.0);
        Map<String, Double> pointB = new HashMap<>(); pointB.put("lat", 0.001); pointB.put("lng", 0.001);
        run.put("route", java.util.Arrays.asList(pointA, pointB));
        Tasks.await(root.child("runs/fixture_demo").setValue(run), 15, TimeUnit.SECONDS);
        context.startActivity(new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        // Đợi thay đổi cấu hình màn hình hoàn tất trước khi giữ tham chiếu Activity.
        SystemClock.sleep(2500);
        MainActivity home = (MainActivity) waitActivity(MainActivity.class);
        long end = SystemClock.uptimeMillis() + 20000;
        while (SystemClock.uptimeMillis() < end) {
            AtomicReference<Boolean> ready = new AtomicReference<>(false);
            ins.runOnMainSync(() -> ready.set(home.findViewById(R.id.open_ai_chat).getVisibility() == View.VISIBLE));
            if (ready.get()) break;
            SystemClock.sleep(250);
        }
        ins.runOnMainSync(() -> assertEquals(View.VISIBLE, home.findViewById(R.id.open_ai_chat).getVisibility()));
        screenshot(ins, "stepwise-home-top.png");
        ins.runOnMainSync(() -> {
            View v = home.findViewById(R.id.dash_distance);
            v.requestRectangleOnScreen(new android.graphics.Rect(0, 0, v.getWidth(), v.getHeight()), true);
        });
        SystemClock.sleep(500);
        screenshot(ins, "stepwise-home-metrics.png");
        int[] ids = {R.id.open_ai_chat, R.id.start_run, R.id.open_goals, R.id.open_history,
                R.id.open_profile, R.id.open_settings, R.id.open_weather};
        Class<?>[] screens = {AiChatActivity.class, TrackActivity.class, GoalActivity.class, HistoryActivity.class,
                ProfileActivity.class, SettingsActivity.class, WeatherActivity.class};
        for (int i = 0; i < ids.length; i++) {
            final int id = ids[i];
            if (id == R.id.open_ai_chat) {
                AtomicReference<android.graphics.Rect> bounds = new AtomicReference<>();
                ins.runOnMainSync(() -> { android.graphics.Rect r = new android.graphics.Rect();
                    assertTrue(home.findViewById(id).getGlobalVisibleRect(r)); bounds.set(r); });
                float x = bounds.get().centerX(), y = bounds.get().centerY();
                long now = SystemClock.uptimeMillis();
                ins.sendPointerSync(android.view.MotionEvent.obtain(now, now, android.view.MotionEvent.ACTION_DOWN, x, y, 0));
                ins.sendPointerSync(android.view.MotionEvent.obtain(now, now + 50, android.view.MotionEvent.ACTION_UP, x, y, 0));
            } else ins.runOnMainSync(() -> { View v = home.findViewById(id); v.requestRectangleOnScreen(
                    new android.graphics.Rect(0, 0, v.getWidth(), v.getHeight()), true); v.performClick(); });
            waitActivity(screens[i]);
            SystemClock.sleep(900);
            screenshot(ins, "stepwise-screen-" + screens[i].getSimpleName() + ".png");
            if (screens[i] == HistoryActivity.class) {
                Activity historyScreen = waitActivity(HistoryActivity.class);
                AtomicReference<View> first = new AtomicReference<>();
                long itemDeadline = SystemClock.uptimeMillis() + 12000;
                while (SystemClock.uptimeMillis() < itemDeadline && first.get() == null) {
                    ins.runOnMainSync(() -> {
                        androidx.recyclerview.widget.RecyclerView list = historyScreen.findViewById(R.id.history_list);
                        if (list.getChildCount() > 0) first.set(list.getChildAt(0));
                    });
                    if (first.get() == null) SystemClock.sleep(250);
                }
                assertNotNull("Fixture run should appear", first.get());
                ins.runOnMainSync(() -> first.get().performClick());
                SystemClock.sleep(1200);
                screenshot(ins, "stepwise-screen-HistoryDetail.png");
                ins.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
                waitActivity(HistoryActivity.class);
            }
            ins.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
            waitActivity(MainActivity.class);
        }
        nav(ins, home, R.id.nav_goals);
        Activity goals = waitActivity(GoalActivity.class);
        assertSelected(ins, goals, R.id.nav_goals);
        screenshot(ins, "stepwise-screen-GoalsNavigation.png");
        nav(ins, goals, R.id.nav_history);
        Activity history = waitActivity(HistoryActivity.class);
        assertSelected(ins, history, R.id.nav_history);
        screenshot(ins, "stepwise-screen-HistoryNavigation.png");
        nav(ins, history, R.id.nav_profile);
        Activity profileScreen = waitActivity(ProfileActivity.class);
        assertSelected(ins, profileScreen, R.id.nav_profile);
        screenshot(ins, "stepwise-screen-ProfileNavigation.png");
        nav(ins, profileScreen, R.id.nav_home);
        onView(withText(R.string.nav_discard_action)).perform(click());
        MainActivity returnedHome = (MainActivity) waitActivity(MainActivity.class);
        assertSelected(ins, returnedHome, R.id.nav_home);
        ins.runOnMainSync(() -> {
            ScrollView scroll = findScroll(returnedHome.findViewById(R.id.main));
            assertNotNull(scroll); scroll.fullScroll(View.FOCUS_DOWN);
        });
        SystemClock.sleep(500);
        screenshot(ins, "stepwise-home-bottom.png");
        ins.runOnMainSync(() -> returnedHome.findViewById(R.id.sign_out).performClick());
        waitActivity(LoginActivity.class);
        SystemClock.sleep(500);
        screenshot(ins, "stepwise-screen-LoginActivity.png");
        Activity login = waitActivity(LoginActivity.class);
        ins.runOnMainSync(() -> {
            View google = login.findViewById(R.id.google_sign_in);
            assertTrue("Google button must be configured", google.isEnabled());
            google.performClick();
        });
        long pickerDeadline = SystemClock.uptimeMillis() + 15000;
        boolean pickerShown = false;
        while (SystemClock.uptimeMillis() < pickerDeadline) {
            android.view.accessibility.AccessibilityNodeInfo window = ins.getUiAutomation().getRootInActiveWindow();
            if (window != null && window.getPackageName() != null
                    && "com.google.android.gms".contentEquals(window.getPackageName())) {
                pickerShown = true; break;
            }
            SystemClock.sleep(250);
        }
        assertTrue("Google account picker should open", pickerShown);
        ins.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
        ins.runOnMainSync(() -> { if (topActivity() != null) topActivity().finish(); });
        auth.signOut(); db.goOffline();
    }

    private static void nav(Instrumentation ins, Activity activity, int id) {
        ins.runOnMainSync(() -> ((com.google.android.material.bottomnavigation.BottomNavigationView)
                activity.findViewById(R.id.bottom_navigation)).setSelectedItemId(id));
    }
    private static void assertSelected(Instrumentation ins, Activity activity, int id) {
        SystemClock.sleep(400);
        ins.runOnMainSync(() -> {
            com.google.android.material.bottomnavigation.BottomNavigationView bar = activity.findViewById(R.id.bottom_navigation);
            assertEquals(id, bar.getSelectedItemId());
            for (int item : new int[]{R.id.nav_home, R.id.nav_goals, R.id.nav_history, R.id.nav_profile}) {
                View target = bar.findViewById(item);
                android.graphics.Rect bounds = new android.graphics.Rect();
                assertTrue("Navigation destination must remain visible", target != null && target.isShown()
                        && target.getGlobalVisibleRect(bounds) && bounds.width() > 0 && bounds.height() > 0);
            }
        });
    }

    private static ScrollView findScroll(View view) {
        if (view instanceof ScrollView) return (ScrollView) view;
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                ScrollView found = findScroll(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }
    private static Activity topActivity() {
        for (Activity a : ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)) return a;
        return null;
    }
    private static Activity waitActivity(Class<?> type) {
        Instrumentation ins = InstrumentationRegistry.getInstrumentation();
        long end = SystemClock.uptimeMillis() + 15000;
        while (SystemClock.uptimeMillis() < end) {
            AtomicReference<Activity> value = new AtomicReference<>();
            ins.runOnMainSync(() -> value.set(topActivity()));
            if (type.isInstance(value.get())) return value.get();
            SystemClock.sleep(200);
        }
        throw new AssertionError("Screen not opened: " + type.getSimpleName());
    }
    private static void screenshot(Instrumentation ins, String name) throws Exception {
        Bitmap bitmap = ins.getUiAutomation().takeScreenshot();
        assertNotNull(bitmap);
        File file = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), name);
        try (FileOutputStream out = new FileOutputStream(file)) { bitmap.compress(Bitmap.CompressFormat.PNG, 100, out); }
        bitmap.recycle();
    }
}
