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
        Map<String, Object> aiReview = new HashMap<>();
        aiReview.put("text", "Nhận xét minh họa: bạn đã có những bước vận động hôm nay.");
        aiReview.put("source", "ai"); aiReview.put("createdAt", System.currentTimeMillis());
        aiReview.put("inputHash", "fixture");
        Tasks.await(root.child("reviews/ai_day_" + today).setValue(aiReview), 15, TimeUnit.SECONDS);
        Tasks.await(root.child("steps").child(today).child("stepCount").setValue(3250), 15, TimeUnit.SECONDS);
        java.time.LocalDate fixtureDay = java.time.LocalDate.parse(today);
        com.google.firebase.database.DatabaseReference daily = root.child("goals/daily_steps");
        Map<String, Object> oldGoal = new HashMap<>();
        oldGoal.put("goalId", "daily_steps"); oldGoal.put("metric", "steps"); oldGoal.put("period", "daily");
        Map<String, Object> oldHistory = new HashMap<>();
        Map<String, Object> oldActive = new HashMap<>(); oldActive.put("state", "active"); oldActive.put("targetValue", 5000);
        Map<String, Object> oldPending = new HashMap<>(); oldPending.put("state", "deleted");
        oldHistory.put(fixtureDay.minusDays(1).toString(), oldActive);
        oldHistory.put(fixtureDay.plusDays(1).toString(), oldPending);
        oldGoal.put("history", oldHistory);
        Tasks.await(daily.setValue(oldGoal), 15, TimeUnit.SECONDS);
        for (String metric : new String[]{"distance", "calories"}) {
            Map<String, Object> goal = new HashMap<>(); goal.put("goalId", "daily_" + metric);
            goal.put("metric", metric); goal.put("period", "daily");
            Map<String, Object> entry = new HashMap<>(); entry.put("state", "active");
            entry.put("targetValue", "distance".equals(metric) ? 5000 : 500);
            Map<String, Object> history = new HashMap<>(); history.put(today, entry); goal.put("history", history);
            Tasks.await(root.child("goals/daily_" + metric).setValue(goal), 15, TimeUnit.SECONDS);
        }
        Map<String, Object> run = new HashMap<>();
        run.put("status", "finished"); run.put("startedAt", System.currentTimeMillis());
        run.put("activeSeconds", 1200); run.put("distanceMeters", 2400); run.put("stepCount", 2600);
        Map<String, Double> pointA = new HashMap<>(); pointA.put("lat", 10.7769); pointA.put("lng", 106.7009);
        Map<String, Double> pointB = new HashMap<>(); pointB.put("lat", 10.7780); pointB.put("lng", 106.7030);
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
        ins.runOnMainSync(() -> {
            AiChatSession.bind(auth);
            assertFalse(AiChatSession.hasConsent());
            AiChatSession.grantConsent();
            assertTrue(AiChatSession.hasConsent());
            AiChatSession.clear();
            AiChatSession.bind(auth);
            assertFalse(AiChatSession.hasConsent());
        });
        screenshot(ins, "stepwise-home-top.png");
        ins.runOnMainSync(() -> {
            View v = home.findViewById(R.id.dash_distance);
            v.requestRectangleOnScreen(new android.graphics.Rect(0, 0, v.getWidth(), v.getHeight()), true);
        });
        SystemClock.sleep(500);
        screenshot(ins, "stepwise-home-metrics.png");
        captureView(ins, home, R.id.dash_week_rows, "stepwise-chart-steps.png");
        captureView(ins, home, R.id.review_ai_text, "stepwise-review-ai-fixture.png");
        int[] ids = {R.id.open_ai_chat, R.id.nav_run};
        Class<?>[] screens = {AiChatActivity.class, TrackActivity.class};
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
            if (screens[i] == TrackActivity.class) {
                Activity track = waitActivity(TrackActivity.class);
                long goalDeadline = SystemClock.uptimeMillis() + 12000;
                AtomicReference<String> progress = new AtomicReference<>("");
                while (SystemClock.uptimeMillis() < goalDeadline && !progress.get().contains("3250")) {
                    ins.runOnMainSync(() -> progress.set(((android.widget.TextView) track.findViewById(R.id.track_goal_steps)).getText().toString()));
                    if (!progress.get().contains("3250")) SystemClock.sleep(250);
                }
                assertTrue(progress.get(), progress.get().contains("3250") && progress.get().contains("5000"));
                captureView(ins, track, R.id.track_goal_steps, "stepwise-track-goals.png");
                ins.runOnMainSync(() -> {
                    String distance = ((android.widget.TextView) track.findViewById(R.id.track_goal_distance)).getText().toString();
                    String calories = ((android.widget.TextView) track.findViewById(R.id.track_goal_calories)).getText().toString();
                    assertTrue(distance, distance.contains("48%"));
                    assertTrue(calories, calories.contains("chưa có số liệu"));
                    assertEquals(View.VISIBLE, track.findViewById(R.id.track_goal_distance_bar).getVisibility());
                    assertEquals(View.GONE, track.findViewById(R.id.track_goal_calories_bar).getVisibility());
                });
            }
            if (screens[i] == AiChatActivity.class) {
                Activity chat = waitActivity(AiChatActivity.class);
                ins.runOnMainSync(() -> {
                    ((android.widget.EditText) chat.findViewById(R.id.chat_input)).setText("Hôm nay tôi nên vận động thế nào?");
                    chat.findViewById(R.id.chat_send).performClick();
                });
                SystemClock.sleep(500);
                ins.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
                ins.runOnMainSync(() -> {
                    assertFalse(AiChatSession.hasConsent());
                    assertFalse(AiChatSession.pending);
                    assertTrue(AiChatSession.messages.isEmpty());
                    chat.findViewById(R.id.chat_send).performClick();
                });
                SystemClock.sleep(500);
                ins.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
                ins.runOnMainSync(() -> { assertFalse(AiChatSession.hasConsent()); assertFalse(AiChatSession.pending); });
                org.json.JSONObject fixtureSummary = AiChatSession.summary(Tasks.await(root.get(), 10, TimeUnit.SECONDS));
                AiChatSession.Message aiProposal = AiChatSession.messageFromResponse(context,
                        "{\"answer\":\"Mục tiêu tham khảo\",\"goal\":{\"metric\":\"steps\",\"period\":\"weekly\",\"unit\":\"steps\",\"value\":6400}}", fixtureSummary);
                assertFalse(Tasks.await(root.child("goals/weekly_steps").get(), 10, TimeUnit.SECONDS).exists());
                ins.runOnMainSync(() -> { AiChatSession.messages.add(aiProposal); chat.recreate(); });
                SystemClock.sleep(2000);
                Activity refreshedChat = waitActivity(AiChatActivity.class);
                screenshot(ins, "stepwise-chat-ai-fixture.png");
                ins.runOnMainSync(() -> ((android.widget.ScrollView) refreshedChat.findViewById(R.id.chat_scroll)).fullScroll(View.FOCUS_DOWN));
                onView(withText(R.string.chat_goal_action)).perform(click());
                Activity proposedGoals = waitActivity(GoalActivity.class);
                ins.runOnMainSync(() -> {
                    assertEquals(View.VISIBLE, proposedGoals.findViewById(R.id.weekly_section).getVisibility());
                    android.widget.LinearLayout list = proposedGoals.findViewById(R.id.weekly_goals_container);
                    android.widget.EditText input = list.getChildAt(0).findViewById(R.id.goal_input);
                    assertEquals("6400", input.getText().toString());
                });
                assertFalse(Tasks.await(root.child("goals/weekly_steps").get(), 10, TimeUnit.SECONDS).exists());
                ins.runOnMainSync(() -> {
                    android.widget.LinearLayout list = proposedGoals.findViewById(R.id.weekly_goals_container);
                    View card = list.getChildAt(0);
                    ((android.widget.EditText) card.findViewById(R.id.goal_input)).setText("6500");
                    card.findViewById(R.id.goal_save).performClick();
                });
                long saveDeadline = SystemClock.uptimeMillis() + 12000;
                Object confirmed = null;
                while (SystemClock.uptimeMillis() < saveDeadline) {
                    confirmed = Tasks.await(root.child("goals/weekly_steps/history/" + today + "/targetValue").get(), 5, TimeUnit.SECONDS).getValue();
                    if (confirmed instanceof Number && ((Number) confirmed).intValue() == 6500) break;
                    SystemClock.sleep(250);
                }
                assertTrue("Confirmed goal should be saved", confirmed instanceof Number && ((Number) confirmed).intValue() == 6500);
                ins.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
                waitActivity(AiChatActivity.class);
                ins.runOnMainSync(() -> AiChatSession.messages.clear());
            }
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
            if (screens[i] == AiChatActivity.class) {
                ins.runOnMainSync(() -> topActivity().finish());
            } else ins.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
            waitActivity(MainActivity.class);
        }
        nav(ins, home, R.id.nav_goals);
        Activity goals = waitActivity(GoalActivity.class);
        assertSelected(ins, goals, R.id.nav_goals);
        AtomicReference<com.example.stepwise.databinding.ViewStepwiseGoalBinding> stepCard = new AtomicReference<>();
        long goalReadyDeadline = SystemClock.uptimeMillis() + 20000;
        while (SystemClock.uptimeMillis() < goalReadyDeadline) {
            ins.runOnMainSync(() -> {
                android.widget.LinearLayout group = goals.findViewById(R.id.goals_container);
                if (group.getChildCount() > 0) stepCard.set(com.example.stepwise.databinding.ViewStepwiseGoalBinding.bind(group.getChildAt(0)));
            });
            AtomicReference<Boolean> ready = new AtomicReference<>(false);
            ins.runOnMainSync(() -> ready.set(stepCard.get() != null && stepCard.get().goalSave.isEnabled()
                    && stepCard.get().goalPending.getVisibility() == View.VISIBLE));
            if (ready.get()) break;
            SystemClock.sleep(250);
        }
        ins.runOnMainSync(() -> {
            assertNotNull(stepCard.get());
            assertEquals("Fixture pending change must be visible", View.VISIBLE, stepCard.get().goalPending.getVisibility());
            stepCard.get().goalInput.setText("6000");
            assertTrue(stepCard.get().goalSave.isEnabled());
            stepCard.get().goalSave.performClick();
        });
        onView(withText(R.string.goal_confirm)).perform(click());
        long deadline = SystemClock.uptimeMillis() + 12000;
        com.google.firebase.database.DataSnapshot stored = null;
        while (SystemClock.uptimeMillis() < deadline) {
            stored = Tasks.await(daily.get(), 5, TimeUnit.SECONDS);
            Number value = (Number) stored.child("history").child(today).child("targetValue").getValue();
            if (value != null && value.intValue() == 6000) break;
            SystemClock.sleep(250);
        }
        assertNotNull(stored);
        assertEquals(6000, ((Number) stored.child("history").child(today).child("targetValue").getValue()).intValue());
        assertEquals(5000, ((Number) stored.child("history").child(fixtureDay.minusDays(1).toString()).child("targetValue").getValue()).intValue());
        assertEquals("deleted", stored.child("history").child(fixtureDay.plusDays(1).toString()).child("state").getValue(String.class));
        ins.runOnMainSync(() -> {
            goals.findViewById(R.id.goal_tab_week).performClick();
            assertEquals(View.VISIBLE, goals.findViewById(R.id.weekly_section).getVisibility());
        });
        SystemClock.sleep(500);
        screenshot(ins, "stepwise-goals-week.png");
        ins.runOnMainSync(() -> {
            goals.findViewById(R.id.goal_tab_day).performClick();
            assertEquals(View.VISIBLE, goals.findViewById(R.id.goals_container).getVisibility());
        });
        SystemClock.sleep(700);
        screenshot(ins, "stepwise-screen-GoalsNavigation.png");
        nav(ins, goals, R.id.nav_history);
        Activity history = waitActivity(HistoryActivity.class);
        assertSelected(ins, history, R.id.nav_history);
        screenshot(ins, "stepwise-screen-HistoryNavigation.png");
        AtomicReference<View> historyItem = new AtomicReference<>();
        long historyDeadline = SystemClock.uptimeMillis() + 12000;
        while (historyItem.get() == null && SystemClock.uptimeMillis() < historyDeadline) {
            ins.runOnMainSync(() -> {
                androidx.recyclerview.widget.RecyclerView list = history.findViewById(R.id.history_list);
                if (list.getChildCount() > 0) historyItem.set(list.getChildAt(0));
            });
            if (historyItem.get() == null) SystemClock.sleep(250);
        }
        assertNotNull(historyItem.get());
        ins.runOnMainSync(() -> historyItem.get().performClick());
        SystemClock.sleep(500);
        screenshot(ins, "stepwise-history-detail.png");
        captureView(ins, history, R.id.history_share, "stepwise-history-actions.png");
        captureView(ins, history, R.id.history_route, "stepwise-history-route.png");
        ins.runOnMainSync(() -> {
            assertEquals(View.VISIBLE, history.findViewById(R.id.history_map_open).getVisibility());
            history.findViewById(R.id.history_map_open).performClick();
        });
        long mapDeadline = SystemClock.uptimeMillis() + 20000;
        AtomicReference<String> mapResult = new AtomicReference<>("");
        while (SystemClock.uptimeMillis() < mapDeadline && mapResult.get().isEmpty()) {
            ins.runOnMainSync(() -> {
                String status = ((android.widget.TextView) history.findViewById(R.id.history_map_status)).getText().toString();
                if (history.findViewById(R.id.history_map_frame).getVisibility() == View.VISIBLE
                        && status.equals(history.getString(R.string.map_privacy))) mapResult.set("loaded");
                else if (status.equals(history.getString(R.string.map_failed))) mapResult.set("fallback");
            });
            if (mapResult.get().isEmpty()) SystemClock.sleep(250);
        }
        assertFalse("Map or fallback should become visible", mapResult.get().isEmpty());
        if ("loaded".equals(mapResult.get())) {
            SystemClock.sleep(7000); // Chờ các lớp bản đồ tải sau callback style.
            captureView(ins, history, R.id.history_map_frame, "stepwise-history-map-fixture.png");
        }
        android.os.Bundle mapStatus = new android.os.Bundle();
        mapStatus.putString("stepwise_map_result", mapResult.get());
        ins.sendStatus(0, mapStatus);
        AtomicReference<int[]> mapShapes = new AtomicReference<>();
        if ("loaded".equals(mapResult.get())) {
            ins.runOnMainSync(() -> {
                android.widget.FrameLayout host = history.findViewById(R.id.history_map_host);
                ((org.maplibre.android.maps.MapView) host.getChildAt(0)).getMapAsync(map ->
                        mapShapes.set(new int[]{map.getPolylines().size(), map.getMarkers().size()}));
            });
            long shapesDeadline = SystemClock.uptimeMillis() + 5000;
            while (mapShapes.get() == null && SystemClock.uptimeMillis() < shapesDeadline) SystemClock.sleep(100);
            assertNotNull(mapShapes.get());
            assertEquals(1, mapShapes.get()[0]); assertEquals(2, mapShapes.get()[1]);
        }
        ins.runOnMainSync(() -> {
            if ("loaded".equals(mapResult.get())) {
                assertTrue(history.findViewById(R.id.history_map_logo).isShown());
                assertTrue(history.findViewById(R.id.history_map_copyright_provider).isShown());
                assertTrue(history.findViewById(R.id.history_map_copyright_osm).isShown());
            } else assertEquals(View.VISIBLE, history.findViewById(R.id.history_route).getVisibility());
        });
        if ("loaded".equals(mapResult.get())) {
            ins.runOnMainSync(() -> org.maplibre.android.MapLibre.setConnected(false));
            SystemClock.sleep(1000);
            ins.runOnMainSync(() -> {
                assertEquals(View.VISIBLE, history.findViewById(R.id.history_map_frame).getVisibility());
                org.maplibre.android.MapLibre.setConnected(null);
            });
            android.os.Bundle offlineStatus = new android.os.Bundle();
            offlineStatus.putString("stepwise_map_offline", "existing_map");
            ins.sendStatus(0, offlineStatus);
        }
        ins.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
        waitActivity(HistoryActivity.class);
        nav(ins, history, R.id.nav_profile);
        Activity profileScreen = waitActivity(ProfileActivity.class);
        assertSelected(ins, profileScreen, R.id.nav_profile);
        screenshot(ins, "stepwise-screen-ProfileNavigation.png");
        nav(ins, profileScreen, R.id.nav_settings);
        onView(withText(R.string.nav_discard_action)).perform(click());
        Activity settings = waitActivity(SettingsActivity.class);
        assertSelected(ins, settings, R.id.nav_settings);
        screenshot(ins, "stepwise-settings-reminder.png");
        ins.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
        profileScreen = waitActivity(ProfileActivity.class);
        nav(ins, profileScreen, R.id.nav_home);
        SystemClock.sleep(1200);
        onView(withText(R.string.nav_discard_action)).perform(click());
        MainActivity returnedHome = (MainActivity) waitActivity(MainActivity.class);
        assertSelected(ins, returnedHome, R.id.nav_home);
        nav(ins, returnedHome, R.id.nav_weather);
        Activity weather = waitActivity(WeatherActivity.class);
        SystemClock.sleep(1500);
        screenshot(ins, "stepwise-weather.png");
        ins.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
        waitActivity(MainActivity.class);
        ins.runOnMainSync(() -> {
            ScrollView scroll = findScroll(returnedHome.findViewById(R.id.main));
            assertNotNull(scroll); scroll.fullScroll(View.FOCUS_DOWN);
        });
        SystemClock.sleep(500);
        screenshot(ins, "stepwise-home-bottom.png");
        nav(ins, returnedHome, R.id.nav_profile);
        Activity signOutProfile = waitActivity(ProfileActivity.class);
        ins.runOnMainSync(() -> signOutProfile.findViewById(R.id.profile_sign_out).performClick());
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
        ins.runOnMainSync(() -> {
            int barId = id == R.id.nav_home || id == R.id.nav_goals || id == R.id.nav_weather ? R.id.bottom_navigation : R.id.bottom_navigation_end;
            ((com.google.android.material.bottomnavigation.BottomNavigationView) activity.findViewById(barId)).setSelectedItemId(id);
        });
    }
    private static void assertSelected(Instrumentation ins, Activity activity, int id) {
        SystemClock.sleep(400);
        ins.runOnMainSync(() -> {
            int barId = id == R.id.nav_home || id == R.id.nav_goals || id == R.id.nav_weather ? R.id.bottom_navigation : R.id.bottom_navigation_end;
            com.google.android.material.bottomnavigation.BottomNavigationView bar = activity.findViewById(barId);
            assertEquals(id, bar.getSelectedItemId());
            for (int item : new int[]{R.id.nav_home, R.id.nav_goals, R.id.nav_weather, R.id.nav_run, R.id.nav_history, R.id.nav_profile, R.id.nav_settings}) {
                View target = activity.findViewById(item);
                android.graphics.Rect bounds = new android.graphics.Rect();
                assertTrue("Navigation destination must remain visible", target != null && target.isShown()
                        && target.getGlobalVisibleRect(bounds) && bounds.width() > 0 && bounds.height() > 0);
                int minimum = Math.round(48 * activity.getResources().getDisplayMetrics().density);
                assertTrue("Navigation target is too short: " + item, bounds.height() + 2 >= minimum);
                assertEquals("Destination must be fully visible", target.getWidth(), bounds.width());
                android.os.Bundle geometry = new android.os.Bundle();
                geometry.putString("nav_target_dp", activity.getResources().getResourceEntryName(item) + ":" + Math.round(bounds.width() / activity.getResources().getDisplayMetrics().density));
                ins.sendStatus(0, geometry);
            }
            if (id == R.id.nav_home) {
                android.graphics.Rect navBounds = new android.graphics.Rect(), chatBounds = new android.graphics.Rect();
                View chat = activity.findViewById(R.id.open_ai_chat);
                if (chat != null && chat.isShown()) {
                    activity.findViewById(R.id.nav_container).getGlobalVisibleRect(navBounds);
                    chat.getGlobalVisibleRect(chatBounds);
                    assertFalse("Chat must not cover navigation", android.graphics.Rect.intersects(navBounds, chatBounds));
                    android.graphics.Rect runBounds = new android.graphics.Rect();
                    activity.findViewById(R.id.nav_run).getGlobalVisibleRect(runBounds);
                    assertFalse("Chat must not cover run action", android.graphics.Rect.intersects(runBounds, chatBounds));
                }
            }
        });
    }
    private static void captureView(Instrumentation ins, Activity activity, int id, String name) throws Exception {
        ins.runOnMainSync(() -> {
            View view = activity.findViewById(id);
            view.requestRectangleOnScreen(new android.graphics.Rect(0, 0, view.getWidth(), view.getHeight()), true);
        });
        SystemClock.sleep(700);
        screenshot(ins, name);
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
        if ("true".equals(InstrumentationRegistry.getArguments().getString("stepwiseNoScreenshots"))) return;
        Bitmap bitmap = ins.getUiAutomation().takeScreenshot();
        assertNotNull(bitmap);
        File file = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "report_" + name);
        try (FileOutputStream out = new FileOutputStream(file)) { bitmap.compress(Bitmap.CompressFormat.PNG, 100, out); }
        bitmap.recycle();
    }
}
