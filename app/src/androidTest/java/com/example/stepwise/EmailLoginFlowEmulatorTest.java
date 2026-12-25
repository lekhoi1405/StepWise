package com.example.stepwise;

import static androidx.test.espresso.Espresso.closeSoftKeyboard;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static org.junit.Assert.*;
import android.content.Context;
import android.os.SystemClock;
import android.view.View;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.FirebaseDatabase;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;

/** Phiên Firebase mặc định trong tiến trình test được thay bằng project demo/emulator. */
@RunWith(AndroidJUnit4.class)
public class EmailLoginFlowEmulatorTest {
    @Test public void registrationVerificationAndSignInFlow() throws Exception {
        Assume.assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("stepwiseAuthEmulator")));
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        if (!FirebaseApp.getApps(context).isEmpty()) FirebaseApp.getInstance().delete();
        FirebaseApp app = FirebaseApp.initializeApp(context, new FirebaseOptions.Builder()
                .setApplicationId("1:123456789:android:ui-fixture").setApiKey("fixture-key")
                .setProjectId("demo-stepwise").setDatabaseUrl("https://demo-stepwise.firebaseio.com").build());
        FirebaseAuth auth = FirebaseAuth.getInstance(app);
        auth.useEmulator("127.0.0.1", 9099);
        FirebaseDatabase.getInstance(app).useEmulator("127.0.0.1", 9000);
        auth.signOut();
        String email = "ui-fixture-" + System.currentTimeMillis() + "@example.test";
        String password = "Fixture-password-123";
        try (ActivityScenario<LoginActivity> scenario = ActivityScenario.launch(LoginActivity.class)) {
            onView(withId(R.id.auth_submit)).perform(scrollTo(), click());
            scenario.onActivity(activity -> {
                assertNotNull(((com.google.android.material.textfield.TextInputLayout)
                        activity.findViewById(R.id.auth_email_layout)).getError());
                assertNotNull(((com.google.android.material.textfield.TextInputLayout)
                        activity.findViewById(R.id.auth_password_layout)).getError());
            });
            onView(withId(R.id.auth_register)).perform(scrollTo(), click());
            scenario.onActivity(activity -> assertEquals(View.VISIBLE,
                    activity.findViewById(R.id.auth_confirm_layout).getVisibility()));
            pressBack();
            scenario.onActivity(activity -> assertEquals(View.GONE,
                    activity.findViewById(R.id.auth_confirm_layout).getVisibility()));
            onView(withId(R.id.auth_register)).perform(scrollTo(), click());
            onView(withId(R.id.auth_email)).perform(scrollTo(), replaceText("not-an-email"));
            onView(withId(R.id.auth_password)).perform(scrollTo(), replaceText(password));
            onView(withId(R.id.auth_confirm)).perform(scrollTo(), replaceText("different"));
            closeSoftKeyboard();
            onView(withId(R.id.auth_submit)).perform(scrollTo(), click());
            scenario.onActivity(activity -> {
                assertNotNull(((com.google.android.material.textfield.TextInputLayout)
                        activity.findViewById(R.id.auth_email_layout)).getError());
                assertNotNull(((com.google.android.material.textfield.TextInputLayout)
                        activity.findViewById(R.id.auth_confirm_layout)).getError());
            });
            onView(withId(R.id.auth_email)).perform(scrollTo(), replaceText(email));
            onView(withId(R.id.auth_password)).perform(scrollTo(), replaceText("12345"));
            onView(withId(R.id.auth_confirm)).perform(scrollTo(), replaceText("12345"));
            closeSoftKeyboard();
            onView(withId(R.id.auth_submit)).perform(scrollTo(), click());
            scenario.onActivity(activity -> assertNotNull(((com.google.android.material.textfield.TextInputLayout)
                    activity.findViewById(R.id.auth_password_layout)).getError()));
            onView(withId(R.id.auth_password)).perform(scrollTo(), replaceText(password));
            onView(withId(R.id.auth_confirm)).perform(scrollTo(), replaceText(password));
            closeSoftKeyboard();
            onView(withId(R.id.auth_submit)).perform(scrollTo(), click());
            waitFor(scenario, R.id.auth_verify_panel, true, 30000);
            waitForResendCooldown(scenario);
            onView(withId(R.id.auth_verified)).perform(scrollTo(), click());
            waitForStatus(scenario, R.string.auth_verification_pending);
            scenario.recreate();
            waitFor(scenario, R.id.auth_verify_panel, true, 20000);
            onView(withId(R.id.auth_switch_account)).perform(scrollTo(), click());
            waitFor(scenario, R.id.auth_fields, true, 10000);
            onView(withId(R.id.auth_email)).perform(scrollTo(), replaceText(email));
            closeSoftKeyboard();
            onView(withId(R.id.auth_reset)).perform(scrollTo(), click());
            onView(withText(R.string.auth_send)).perform(click());
            waitForStatus(scenario, R.string.auth_email_sent);
            onView(withId(R.id.auth_register)).perform(scrollTo(), click());
            onView(withId(R.id.auth_password)).perform(scrollTo(), replaceText(password));
            onView(withId(R.id.auth_confirm)).perform(scrollTo(), replaceText(password));
            closeSoftKeyboard();
            onView(withId(R.id.auth_submit)).perform(scrollTo(), click());
            waitForStatus(scenario, R.string.auth_email_conflict);
            onView(withId(R.id.auth_back)).perform(scrollTo(), click());
            onView(withId(R.id.auth_email)).perform(scrollTo(), replaceText(email));
            onView(withId(R.id.auth_password)).perform(scrollTo(), replaceText("wrong-password"));
            closeSoftKeyboard();
            onView(withId(R.id.auth_submit)).perform(scrollTo(), click());
            waitForStatus(scenario, R.string.auth_invalid_credentials);
            onView(withId(R.id.auth_password)).perform(scrollTo(), replaceText(password));
            closeSoftKeyboard();
            onView(withId(R.id.auth_submit)).perform(scrollTo(), click());
            waitFor(scenario, R.id.auth_verify_panel, true, 30000);
            String code = EmailAuthEmulatorTest.verificationCode(email);
            assertNotNull(code);
            Tasks.await(auth.applyActionCode(code), 20, TimeUnit.SECONDS);
            onView(withId(R.id.auth_verified)).perform(scrollTo(), click());
            long deadline = SystemClock.uptimeMillis() + 30000;
            boolean profile = false;
            String observed = "none";
            while (SystemClock.uptimeMillis() < deadline) {
                android.view.accessibility.AccessibilityNodeInfo root = InstrumentationRegistry.getInstrumentation()
                        .getUiAutomation().getRootInActiveWindow();
                java.util.concurrent.atomic.AtomicReference<String> screen = new java.util.concurrent.atomic.AtomicReference<>("none");
                InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                    java.util.Collection<android.app.Activity> activities = androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
                            .getInstance().getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED);
                    for (android.app.Activity activity : activities) screen.set(activity.getClass().getSimpleName());
                });
                observed = screen.get();
                if (root != null && !root.findAccessibilityNodeInfosByViewId("com.example.stepwise:id/display_name").isEmpty()) {
                    profile = true; break;
                }
                SystemClock.sleep(250);
            }
            java.util.concurrent.atomic.AtomicReference<String> state = new java.util.concurrent.atomic.AtomicReference<>("none");
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                for (android.app.Activity activity : androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
                        .getInstance().getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)) {
                    if (activity instanceof LoginActivity) {
                        android.widget.TextView status = activity.findViewById(R.id.login_status);
                        int[] known = {R.string.auth_verification_pending, R.string.auth_verification_error,
                                R.string.auth_error, R.string.auth_invalid_credentials, R.string.auth_working};
                        for (int id : known) if (activity.getString(id).contentEquals(status.getText()))
                            state.set(activity.getResources().getResourceEntryName(id));
                    }
                }
            });
            assertTrue("Verified account should reach profile setup; resumed=" + observed + "; status=" + state.get()
                    + "; user=" + (auth.getCurrentUser() != null) + "; verified="
                    + (auth.getCurrentUser() != null && auth.getCurrentUser().isEmailVerified()), profile);
        } finally {
            auth.signOut();
            app.delete();
        }
    }

    private void waitFor(ActivityScenario<LoginActivity> scenario, int id, boolean visible, long timeout) {
        long end = SystemClock.uptimeMillis() + timeout;
        while (SystemClock.uptimeMillis() < end) {
            AtomicBoolean matches = new AtomicBoolean();
            scenario.onActivity(activity -> matches.set((activity.findViewById(id).getVisibility() == View.VISIBLE) == visible));
            if (matches.get()) return;
            SystemClock.sleep(200);
        }
        fail("Expected form state did not appear");
    }

    private void waitForStatus(ActivityScenario<LoginActivity> scenario, int resource) {
        long end = SystemClock.uptimeMillis() + 30000;
        while (SystemClock.uptimeMillis() < end) {
            AtomicBoolean matches = new AtomicBoolean();
            scenario.onActivity(activity -> {
                android.widget.TextView status = activity.findViewById(R.id.login_status);
                matches.set(status.getVisibility() == View.VISIBLE && activity.getString(resource).contentEquals(status.getText()));
            });
            if (matches.get()) return;
            SystemClock.sleep(200);
        }
        fail("Expected status did not appear");
    }

    private void waitForResendCooldown(ActivityScenario<LoginActivity> scenario) {
        long end = SystemClock.uptimeMillis() + 30000;
        while (SystemClock.uptimeMillis() < end) {
            AtomicBoolean matches = new AtomicBoolean();
            scenario.onActivity(activity -> {
                android.widget.TextView resend = activity.findViewById(R.id.auth_resend);
                matches.set(!resend.isEnabled() && resend.getText().toString().startsWith("Gửi lại sau"));
            });
            if (matches.get()) return;
            SystemClock.sleep(200);
        }
        fail("Resend cooldown did not start");
    }
}
