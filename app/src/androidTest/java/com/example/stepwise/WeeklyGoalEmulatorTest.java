package com.example.stepwise;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.matcher.ViewMatchers.withText;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.net.HttpURLConnection;
import java.net.URL;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class WeeklyGoalEmulatorTest {
    private static <T> T await(Task<T> task) throws Exception {
        return Tasks.await(task, 15, TimeUnit.SECONDS);
    }

    @Test public void weeklyEditsDeleteAndUidIsolationInLocalEmulators() throws Exception {
        assumeTrue("Requires explicit local emulators", "true".equals(
                InstrumentationRegistry.getArguments().getString("stepwiseLocalFirebase")));
        Context c = InstrumentationRegistry.getInstrumentation().getTargetContext();
        if (!FirebaseApp.getApps(c).isEmpty()) FirebaseApp.getInstance().delete();
        FirebaseApp app = FirebaseApp.initializeApp(c, new FirebaseOptions.Builder()
                .setProjectId("demo-stepwise").setApplicationId("1:1234567890:android:1234567890abcdef")
                .setApiKey("demo-api-key").setDatabaseUrl("https://demo-stepwise-default-rtdb.firebaseio.com")
                .build());
        FirebaseAuth auth = FirebaseAuth.getInstance(app);
        FirebaseDatabase db = FirebaseDatabase.getInstance(app);
        auth.useEmulator("127.0.0.1", 9099);
        db.useEmulator("127.0.0.1", 9000);
        FirebaseUser first = await(auth.createUserWithEmailAndPassword(
                UUID.randomUUID() + "@fixture.invalid", "LocalFixtureOnly")).getUser();
        assertNotNull(first);
        DatabaseReference root = UserDatabase.userRoot(auth, first.getUid());
        DatabaseReference weekly = root.child("goals").child("weekly_steps");
        LocalDate day = LocalDate.now(GoalHistory.ZONE);
        LocalDate previous = day.minusDays(1);
        Map<String, Object> prior = new HashMap<>();
        prior.put("goalId", "weekly_steps"); prior.put("metric", "steps"); prior.put("period", "weekly");
        Map<String, Object> old = new HashMap<>();
        old.put("state", "active"); old.put("targetValue", 1000);
        Map<String, Object> oldHistory = new HashMap<>();
        oldHistory.put(previous.toString(), old);
        prior.put("history", oldHistory);
        await(weekly.setValue(prior));
        await(root.child("profile").child("displayName").setValue("Fixture"));
        await(root.child("profile").child("activityLevel").setValue("low"));
        await(root.child("profile").child("heightCm").setValue(170));
        await(root.child("goals").child("daily_steps").child("sentinel").setValue("unchanged"));
        await(root.child("steps").child(day.toString()).child("stepCount").setValue(3500));
        await(root.child("steps").child(day.minusDays(1).toString()).child("stepCount").setValue(0));
        await(root.child("steps").child(day.plusDays(1).toString()).child("stepCount").setValue(999999));
        await(root.child("goals").child("daily_steps").child("history")
                .child(day.toString()).child("state").setValue("active"));
        await(root.child("goals").child("daily_steps").child("history")
                .child(day.toString()).child("targetValue").setValue(3000));
        Map<String, Object> finishedRun = new HashMap<>();
        finishedRun.put("status", "finished");
        finishedRun.put("startedAt", System.currentTimeMillis());
        finishedRun.put("distanceMeters", 1200);
        Map<String, Object> location = new HashMap<>(); location.put("lat", 1.0); location.put("lng", 2.0);
        finishedRun.put("route", java.util.Collections.singletonList(location));
        await(root.child("runs/fixture_finished").setValue(finishedRun));
        Map<String, Object> draftRun = new HashMap<>(finishedRun);
        draftRun.put("status", "draft");
        draftRun.put("distanceMeters", 9999);
        await(root.child("runs/fixture_draft").setValue(draftRun));
        Map<String, Object> futureRun = new HashMap<>(finishedRun);
        futureRun.put("startedAt", day.plusDays(1).atStartOfDay(GoalHistory.ZONE).toInstant().toEpochMilli());
        futureRun.put("distanceMeters", 88888);
        await(root.child("runs/fixture_future").setValue(futureRun));
        await(root.child("steps").child(day.minusDays(90).toString()).child("stepCount").setValue(1234));
        org.json.JSONObject chat = AiChatSession.summary(await(root.get()));
        org.json.JSONObject totals = chat.getJSONObject("history_totals");
        assertEquals(4734, totals.getJSONObject("all_recorded").getInt("observed_steps"));
        assertEquals(2, totals.getJSONObject("last_30_calendar_days").getInt("observed_step_days"));
        assertFalse(chat.getJSONObject("observed_steps_last_28_days").has(day.minusDays(90).toString()));
        assertEquals(170, chat.getJSONObject("profile").getInt("heightCm"));
        assertEquals(3500, chat.getJSONObject("observed_steps_last_28_days").getInt(day.toString()));
        assertEquals(0, chat.getJSONObject("observed_steps_last_28_days").getInt(previous.toString()));
        assertFalse(chat.getJSONObject("observed_steps_last_28_days").has(day.minusDays(2).toString()));
        assertEquals(1000, chat.getJSONObject("weekly_goals_steps_meters_kcal").getInt("steps"));
        assertEquals(3000, chat.getJSONObject("active_goals_steps_meters_kcal").getInt("steps"));
        assertEquals(1, chat.getJSONArray("recent_finished_runs").length());
        assertEquals(1200, chat.getJSONArray("recent_finished_runs").getJSONObject(0).getInt("distanceMeters"));
        assertFalse(chat.toString().contains("fixture_finished"));
        assertFalse(chat.toString().contains("displayName"));
        org.json.JSONObject readBack = await(AiChatSession.readSummary(auth, first.getUid()));
        assertEquals(4734, readBack.getJSONObject("history_totals").getJSONObject("all_recorded").getInt("observed_steps"));
        assertFalse(readBack.toString().contains("lat"));
        assertFalse(readBack.toString().contains("lng"));
        assertFalse(readBack.toString().contains("route"));
        try (ActivityScenario<GoalActivity> scenario = ActivityScenario.launch(new Intent(c, GoalActivity.class))) {
            waitEnabled(scenario);
            scenario.onActivity(activity -> activity.findViewById(R.id.goal_tab_week).performClick());
            scenario.onActivity(activity -> {
                ViewGroup cards = activity.findViewById(R.id.weekly_goals_container);
                TextView progress = cards.getChildAt(1).findViewById(R.id.goal_progress);
                assertTrue(progress.getText().toString().contains(Units.distance(1200, Units.isMile(activity))));
                assertTrue(progress.getText().toString().contains("Chưa đủ dữ liệu"));
                TextView stepProgress = cards.getChildAt(0).findViewById(R.id.goal_progress);
                assertTrue(stepProgress.getText().toString().contains("3500"));
            });
            scenario.onActivity(activity -> {
                ViewGroup cards = activity.findViewById(R.id.weekly_goals_container);
                View card = cards.getChildAt(2);
                ((EditText) card.findViewById(R.id.goal_input)).setText("2200");
                card.findViewById(R.id.goal_save).performClick();
                assertFalse(card.findViewById(R.id.goal_save).isEnabled());
            });
            waitTarget(root.child("goals/weekly_calories"), day, "active", 2200);
            assertEquals("weekly", await(root.child("goals/weekly_calories/period").get()).getValue());
            assertEquals(1, await(root.child("goals/weekly_calories/history").get()).getChildrenCount());
            waitEnabled(scenario);
            enter(scenario, 1, "2");
            waitDistance(root.child("goals/weekly_distance"), day,
                    Units.toMeters(2, Units.isMile(c)));
            waitEnabled(scenario);
            enter(scenario, 0, "3500");
            waitTarget(weekly, day, "active", 3500);
            waitEnabled(scenario);
            await(weekly.child("history").child(day.toString()).child("fixtureMarker").setValue("kept"));
            DataSnapshot older = await(weekly.child("history").child(previous.toString()).get());
            assertEquals(1000L, ((Number) older.child("targetValue").getValue()).longValue());
            scenario.onActivity(activity -> {
                ViewGroup cards = activity.findViewById(R.id.weekly_goals_container);
                cards.getChildAt(0).findViewById(R.id.goal_delete).performClick();
            });
            onView(withText(R.string.goal_confirm)).perform(click());
            waitTarget(weekly, day, "deleted", 0);
            assertEquals("kept", await(weekly.child("history").child(day.toString())
                    .child("fixtureMarker").get()).getValue());
            waitEnabled(scenario);
            enter(scenario, 0, "4000");
            waitTarget(weekly, day, "active", 4000);
            assertEquals("kept", await(weekly.child("history").child(day.toString())
                    .child("fixtureMarker").get()).getValue());
            waitEnabled(scenario);
            enter(scenario, 0, "-1");
            DataSnapshot last = await(weekly.child("history").child(day.toString()).get());
            assertEquals(4000L, ((Number) last.child("targetValue").getValue()).longValue());
            assertEquals("unchanged", await(root.child("goals/daily_steps/sentinel").get()).getValue());
            assertEquals("Fixture", await(root.child("profile/displayName").get()).getValue());
            checkPartialDashboard(scenario, auth, first.getUid(), c);
            await(root.child("goals/weekly_calories/period").setValue("unrecognized"));
            waitCardDisabled(scenario, 2);
            assertEquals("unrecognized", await(root.child("goals/weekly_calories/period").get()).getValue());
            assertEquals(2200L, ((Number) await(root.child("goals/weekly_calories/history")
                    .child(day.toString()).child("targetValue").get()).getValue()).longValue());
            db.goOffline();
            waitDisabled(scenario);
            db.goOnline();
            waitEnabled(scenario);
            DataSnapshot afterOffline = await(weekly.child("history").child(day.toString()).get());
            assertEquals(4000L, ((Number) afterOffline.child("targetValue").getValue()).longValue());
        }
        checkProposalFlow(c, first.getUid(), root, day);
        checkStrideProfile(c, first.getUid(), root);
        String firstUid = first.getUid();
        auth.signOut();
        FirebaseUser second = await(auth.createUserWithEmailAndPassword(
                UUID.randomUUID() + "@fixture.invalid", "LocalFixtureOnly")).getUser();
        assertNotNull(second);
        assertNotEquals(firstUid, second.getUid());
        try (ActivityScenario<GoalActivity> secondScreen =
                     ActivityScenario.launch(new Intent(c, GoalActivity.class))) {
            waitEnabled(secondScreen);
            secondScreen.onActivity(activity -> {
                ViewGroup cards = activity.findViewById(R.id.weekly_goals_container);
                TextView current = cards.getChildAt(0).findViewById(R.id.goal_current);
                assertEquals(c.getString(R.string.weekly_goal_not_set), current.getText().toString());
            });
        }
        try (ActivityScenario<GoalActivity> stale =
                     ActivityScenario.launch(GoalActivity.proposalIntent(c, firstUid,
                             GoalProposal.fromAi("steps", "daily", 7000)))) {
            waitEnabled(stale);
            stale.onActivity(activity -> assertEquals(View.GONE,
                    activity.findViewById(R.id.goal_proposal_info).getVisibility()));
            assertFalse(await(db.getReference("users").child(second.getUid())
                    .child("goals/daily_steps").get()).exists());
        }
        assertFalse(await(db.getReference("users").child(second.getUid())
                .child("goals").child("weekly_steps").get()).exists());
        assertThrows(ExecutionException.class, () -> await(db.getReference("users").child(firstUid)
                .child("goals").child("weekly_steps").child("probe").setValue("blocked")));
        String token = await(second.getIdToken(false)).getToken();
        assertNotNull(token);
        HttpURLConnection request = (HttpURLConnection) new URL("http://127.0.0.1:9000/users/"
                + firstUid + "/goals/weekly_steps.json?ns=demo-stepwise-default-rtdb&auth="
                + java.net.URLEncoder.encode(token, "UTF-8")).openConnection();
        request.setConnectTimeout(5000);
        request.setReadTimeout(5000);
        int status = request.getResponseCode();
        request.disconnect();
        assertTrue("Server should deny cross-UID reads", status == 401 || status == 403);
        auth.signOut();
        db.goOffline();
    }

    private static void waitEnabled(ActivityScenario<GoalActivity> scenario) {
        AtomicBoolean ready = new AtomicBoolean();
        AtomicReference<String> status = new AtomicReference<>("");
        for (int i = 0; i < 100 && !ready.get(); i++) {
            scenario.onActivity(activity -> {
                ViewGroup cards = activity.findViewById(R.id.weekly_goals_container);
                ready.set(cards.getChildAt(0).findViewById(R.id.goal_save).isEnabled());
                status.set(((TextView) activity.findViewById(R.id.goals_status)).getText().toString());
            });
            if (!ready.get()) SystemClock.sleep(100);
        }
        assertTrue("Weekly goal view did not become ready: " + status.get(), ready.get());
    }

    private static void enter(ActivityScenario<GoalActivity> scenario, int index, String value) {
        scenario.onActivity(activity -> {
            ViewGroup cards = activity.findViewById(R.id.weekly_goals_container);
            View card = cards.getChildAt(index);
            ((EditText) card.findViewById(R.id.goal_input)).setText(value);
            card.findViewById(R.id.goal_save).performClick();
        });
    }

    private static void waitDisabled(ActivityScenario<GoalActivity> scenario) {
        AtomicBoolean disabled = new AtomicBoolean();
        for (int i = 0; i < 100 && !disabled.get(); i++) {
            scenario.onActivity(activity -> {
                ViewGroup cards = activity.findViewById(R.id.weekly_goals_container);
                disabled.set(!cards.getChildAt(0).findViewById(R.id.goal_save).isEnabled());
            });
            if (!disabled.get()) SystemClock.sleep(100);
        }
        assertTrue("Offline weekly actions must be disabled", disabled.get());
    }

    private static void waitCardDisabled(ActivityScenario<GoalActivity> scenario, int index) {
        AtomicBoolean disabled = new AtomicBoolean();
        for (int i = 0; i < 100 && !disabled.get(); i++) {
            scenario.onActivity(activity -> {
                ViewGroup cards = activity.findViewById(R.id.weekly_goals_container);
                disabled.set(!cards.getChildAt(index).findViewById(R.id.goal_save).isEnabled());
            });
            if (!disabled.get()) SystemClock.sleep(100);
        }
        assertTrue("Invalid weekly data must not be editable", disabled.get());
    }

    private static void checkPartialDashboard(ActivityScenario<GoalActivity> scenario,
                                              FirebaseAuth auth, String uid, Context c) {
        AtomicReference<com.example.stepwise.databinding.ViewStepwiseDashboardBinding> ref = new AtomicReference<>();
        AtomicReference<DashboardController> controller = new AtomicReference<>();
        scenario.onActivity(activity -> {
            com.example.stepwise.databinding.ViewStepwiseDashboardBinding views =
                    com.example.stepwise.databinding.ViewStepwiseDashboardBinding.inflate(activity.getLayoutInflater());
            ref.set(views);
            DashboardController dash = new DashboardController(activity, views);
            controller.set(dash);
            dash.start(auth, uid);
        });
        AtomicBoolean found = new AtomicBoolean();
        for (int i = 0; i < 80 && !found.get(); i++) {
            scenario.onActivity(activity -> found.set(c.getString(R.string.dashboard_threshold_partial)
                    .contentEquals(ref.get().dashProgressNote.getText())));
            if (!found.get()) SystemClock.sleep(100);
        }
        scenario.onActivity(activity -> controller.get().stop());
        assertTrue("Partial steps must not be shown as fully achieved", found.get());
    }

    private static void waitTarget(DatabaseReference goal, LocalDate day, String state, long value)
            throws Exception {
        for (int i = 0; i < 100; i++) {
            DataSnapshot entry = await(goal.child("history").child(day.toString()).get());
            Object actual = entry.child("targetValue").getValue();
            if (state.equals(entry.child("state").getValue())
                    && (value == 0 || actual instanceof Number && ((Number) actual).longValue() == value)) return;
            SystemClock.sleep(100);
        }
        fail("Expected fixture transaction did not complete");
    }

    private static void waitDistance(DatabaseReference goal, LocalDate day, double meters) throws Exception {
        for (int i = 0; i < 100; i++) {
            DataSnapshot entry = await(goal.child("history").child(day.toString()).get());
            Object actual = entry.child("targetValue").getValue();
            if (actual instanceof Number && Math.abs(((Number) actual).doubleValue() - meters) < 0.001) return;
            SystemClock.sleep(100);
        }
        fail("Expected fixture distance was not saved");
    }

    private static void checkProposalFlow(Context c, String uid, DatabaseReference root, LocalDate day)
            throws Exception {
        GoalProposal proposal = GoalProposal.fromAi("steps", "daily", 5000);
        assertNotNull(proposal);
        DatabaseReference daily = root.child("goals/daily_steps/history");
        try (ActivityScenario<GoalActivity> screen =
                     ActivityScenario.launch(GoalActivity.proposalIntent(c, uid, proposal))) {
            waitEnabled(screen);
            screen.onActivity(activity -> {
                ViewGroup cards = activity.findViewById(R.id.goals_container);
                EditText input = cards.getChildAt(0).findViewById(R.id.goal_input);
                assertEquals("5000", input.getText().toString());
                TextView info = activity.findViewById(R.id.goal_proposal_info);
                assertTrue(info.getText().toString().contains(day.toString()));
            });
            assertFalse(await(daily.child(day.plusDays(1).toString()).get()).exists());
            screen.onActivity(activity -> {
                ViewGroup cards = activity.findViewById(R.id.goals_container);
                View card = cards.getChildAt(0);
                ((EditText) card.findViewById(R.id.goal_input)).setText("5200");
                card.findViewById(R.id.goal_save).performClick();
            });
            waitTarget(root.child("goals/daily_steps"), day, "active", 5200);
            assertEquals(5200L, ((Number) await(daily.child(day.toString())
                    .child("targetValue").get()).getValue()).longValue());
        }
        GoalProposal distance = GoalProposal.fromAi("distance", "weekly", 2.5);
        try (ActivityScenario<GoalActivity> screen =
                     ActivityScenario.launch(GoalActivity.proposalIntent(c, uid, distance))) {
            waitEnabled(screen);
            screen.onActivity(activity -> {
                ViewGroup cards = activity.findViewById(R.id.weekly_goals_container);
                String raw = ((EditText) cards.getChildAt(1).findViewById(R.id.goal_input))
                        .getText().toString();
                char separator = java.text.DecimalFormatSymbols.getInstance(
                        activity.getResources().getConfiguration().getLocales().get(0)).getDecimalSeparator();
                double shown = Double.parseDouble(raw.replace(separator, '.'));
                assertEquals(2500, Units.toMeters(shown, Units.isMile(activity)), 0.001);
                TextView info = activity.findViewById(R.id.goal_proposal_info);
                assertTrue(info.getText().toString().contains(day.toString()));
            });
            double saved = ((Number) await(root.child("goals/weekly_distance/history")
                    .child(day.toString()).child("targetValue").get()).getValue()).doubleValue();
            assertEquals(Units.toMeters(2, Units.isMile(c)), saved, 0.001);
        }
    }

    private static void checkStrideProfile(Context c, String uid, DatabaseReference root) throws Exception {
        try (ActivityScenario<ProfileActivity> screen = ActivityScenario.launch(ProfileActivity.editIntent(c, uid))) {
            waitProfile(screen, false);
            screen.onActivity(activity -> {
                activity.findViewById(R.id.stride_estimate_button).performClick();
                EditText input = activity.findViewById(R.id.stride);
                java.util.Locale locale = activity.getResources().getConfiguration().getLocales().get(0);
                assertEquals(0.7055, StrideInput.parse(input.getText(), locale), 0.000001);
                input.setText("-1");
                activity.findViewById(R.id.save_profile).performClick();
                com.google.android.material.textfield.TextInputLayout layout = activity.findViewById(R.id.stride_layout);
                assertNotNull(layout.getError());
                input.setText(new java.text.DecimalFormat("0.0",
                        java.text.DecimalFormatSymbols.getInstance(locale)).format(0.8));
                activity.findViewById(R.id.save_profile).performClick();
            });
            waitDouble(root.child("profile/strideMeters"), 0.8);
        }
        try (ActivityScenario<ProfileActivity> screen = ActivityScenario.launch(ProfileActivity.editIntent(c, uid))) {
            waitProfile(screen, true);
            screen.onActivity(activity -> {
                assertEquals("", ((EditText) activity.findViewById(R.id.stride)).getText().toString());
                activity.findViewById(R.id.save_profile).performClick();
            });
            waitDouble(root.child("profile/strideMeters"), 0.8);
        }
        try (ActivityScenario<ProfileActivity> screen = ActivityScenario.launch(ProfileActivity.editIntent(c, uid))) {
            waitProfile(screen, true);
            screen.onActivity(activity -> {
                java.util.Locale locale = activity.getResources().getConfiguration().getLocales().get(0);
                ((EditText) activity.findViewById(R.id.stride)).setText(new java.text.DecimalFormat("0.0",
                        java.text.DecimalFormatSymbols.getInstance(locale)).format(0.9));
                activity.findViewById(R.id.save_profile).performClick();
            });
            waitDouble(root.child("profile/strideMeters"), 0.9);
        }
        assertEquals(170L, ((Number) await(root.child("profile/heightCm").get()).getValue()).longValue());
        assertEquals("unchanged", await(root.child("goals/daily_steps/sentinel").get()).getValue());
    }

    private static void waitProfile(ActivityScenario<ProfileActivity> screen, boolean existingStride) {
        AtomicBoolean ready = new AtomicBoolean();
        for (int i = 0; i < 100 && !ready.get(); i++) {
            screen.onActivity(activity -> {
                EditText name = activity.findViewById(R.id.display_name);
                View current = activity.findViewById(R.id.stride_current);
                ready.set("Fixture".contentEquals(name.getText())
                        && (!existingStride || current.getVisibility() == View.VISIBLE));
            });
            if (!ready.get()) SystemClock.sleep(100);
        }
        assertTrue("Fixture profile did not load", ready.get());
        SystemClock.sleep(500);
    }

    private static void waitDouble(DatabaseReference ref, double expected) throws Exception {
        for (int i = 0; i < 100; i++) {
            Object value = await(ref.get()).getValue();
            if (value instanceof Number && Math.abs(((Number) value).doubleValue() - expected) < 0.000001) return;
            SystemClock.sleep(100);
        }
        fail("Fixture stride was not saved");
    }
}
