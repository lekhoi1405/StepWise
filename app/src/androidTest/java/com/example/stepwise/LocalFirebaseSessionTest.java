package com.example.stepwise;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.ComponentActivity;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.annotation.NonNull;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;

import com.google.android.gms.tasks.Tasks;
import com.google.android.gms.tasks.Task;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.DecimalFormatSymbols;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

@RunWith(AndroidJUnit4.class)
public class LocalFirebaseSessionTest {
    @Test
    public void signedInSessionReopensAndLogoutIsolatesTheNextUid() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        FirebaseApp demo = startDemo(context);
        FirebaseAuth auth = FirebaseAuth.getInstance(demo);
        FirebaseDatabase database = FirebaseDatabase.getInstance(demo);
        try {
            FirebaseUser first = createFixtureSession(auth);
            assertFalse(await(UserDatabase.hasCurrentProfile(auth)));
            DatabaseReference firstRoot = database.getReference("users").child(first.getUid());
            await(firstRoot.child("goals/testGoal/metric").setValue("steps"));

            openFromLauncher(context);
            awaitText(R.string.profile_heading);
            captureForUiReview(context, "profile-start", R.id.profile_heading);
            tap(R.id.save_profile);
            assertFieldError(R.id.display_name_layout);
            awaitText(R.string.profile_activity_required);
            type(R.id.display_name, "   ");
            type(R.id.age, "24.5");
            type(R.id.height, "-160");
            type(R.id.weight, "NaN");
            tap(R.id.save_profile);
            assertFieldError(R.id.display_name_layout);
            assertFieldError(R.id.age_layout);
            assertFieldError(R.id.height_layout);
            assertFieldError(R.id.weight_layout);
            captureForUiReview(context, "profile-invalid", R.id.weight_layout);
            assertFalse(await(UserDatabase.hasCurrentProfile(auth)));

            type(R.id.display_name, "Tên chưa lưu");
            pressBack();
            openFromLauncher(context);
            awaitText(R.string.profile_heading);
            assertText(R.id.display_name, "");
            type(R.id.display_name, "  Hồ sơ thử A  ");
            type(R.id.age, "31");
            withView(R.id.gender, view -> ((MaterialAutoCompleteTextView) view)
                    .setText(context.getString(R.string.profile_gender_other), false));
            char separator = DecimalFormatSymbols.getInstance(
                    context.getResources().getConfiguration().getLocales().get(0)).getDecimalSeparator();
            type(R.id.height, "165" + separator + "5");
            type(R.id.weight, "62" + separator + "25");
            tap(R.id.activity_moderate);
            waitForConnection(true);
            captureForUiReview(context, "profile-filled", R.id.save_profile);
            pressSaveTwice();
            awaitText(R.string.startup_empty_state);
            DataSnapshot saved = await(firstRoot.child("profile").get());
            assertEquals("Hồ sơ thử A", saved.child("displayName").getValue());
            assertEquals("other", saved.child("gender").getValue());
            assertEquals(31L, saved.child("ageYears").getValue());
            assertEquals(165.5, saved.child("heightCm").getValue());
            assertEquals(62.25, saved.child("weightKg").getValue());
            assertEquals("moderate", saved.child("activityLevel").getValue());
            assertEquals(6, saved.getChildrenCount());
            assertEquals("steps", await(firstRoot.child("goals/testGoal/metric").get()).getValue());
            await(UserDatabase.createProfile(auth, first.getUid(),
                    Collections.singletonMap("displayName", "Duplicate attempt")));
            assertEquals("Hồ sơ thử A", await(firstRoot.child("profile/displayName").get()).getValue());

            pressBack();
            openFromLauncher(context);
            awaitText(R.string.startup_empty_state);
            tap(R.id.sign_out);
            awaitText(R.string.login_title);
            assertNull(auth.getCurrentUser());
            pressBack();
            openFromLauncher(context);
            awaitText(R.string.login_title);

            database.goOffline();
            FirebaseUser second = createFixtureSession(auth);
            assertNotEquals(first.getUid(), second.getUid());
            awaitText(R.string.profile_check_timeout, R.string.profile_check_offline);
            database.goOnline();
            tap(R.id.retry_profile);
            awaitText(R.string.profile_heading);
            assertText(R.id.display_name, "");
            assertText(R.id.gender, "");
            type(R.id.display_name, "Hồ sơ thử B");
            tap(R.id.activity_high);
            waitForConnection(true);
            database.goOffline();
            waitForConnection(false);
            tap(R.id.save_profile);
            awaitText(R.string.profile_save_offline);
            captureForUiReview(context, "profile-offline", R.id.save_profile);
            database.goOnline();
            waitForConnection(true);
            assertFalse(await(UserDatabase.hasCurrentProfile(auth)));
            tap(R.id.save_profile);
            awaitText(R.string.startup_empty_state);
            DatabaseReference secondRoot = database.getReference("users").child(second.getUid());
            DataSnapshot minimal = await(secondRoot.child("profile").get());
            assertEquals(2, minimal.getChildrenCount());
            assertEquals("Hồ sơ thử B", minimal.child("displayName").getValue());
            assertEquals("high", minimal.child("activityLevel").getValue());
            assertThrows(ExecutionException.class,
                    () -> await(firstRoot.child("reviews/privateProbe").get()));
            assertThrows(ExecutionException.class,
                    () -> await(firstRoot.child("profile/displayName").setValue("Wrong owner")));
            assertThrows(ExecutionException.class,
                    () -> await(UserDatabase.createProfile(auth, first.getUid(),
                            Collections.singletonMap("displayName", "Stale UID"))));
            tap(R.id.sign_out);
            awaitText(R.string.login_title);
            assertNull(auth.getCurrentUser());
        } finally {
            stopDemo(demo);
        }
    }

    @Test
    public void permissionErrorsKeepProfileRecoverable() throws Exception {
        assumeTrue("Requires the local permission fixture rules", "true".equals(
                InstrumentationRegistry.getArguments().getString("stepwisePermissionFixture")));
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        FirebaseApp demo = startDemo(context);
        FirebaseAuth auth = FirebaseAuth.getInstance(demo);
        FirebaseDatabase database = FirebaseDatabase.getInstance(demo);
        try {
            FirebaseUser user = createFixtureSession(auth);
            assertFalse(await(UserDatabase.hasCurrentProfile(auth)));
            DatabaseReference access = database.getReference("testProfileAccess").child(user.getUid());
            await(access.child("denyRead").setValue(true));
            openFromLauncher(context);
            awaitText(R.string.profile_check_denied);
            captureForUiReview(context, "profile-read-denied", R.id.retry_profile);
            await(access.child("denyRead").removeValue());
            tap(R.id.retry_profile);
            awaitText(R.string.profile_heading);
            type(R.id.display_name, "Hồ sơ kiểm thử quyền");
            tap(R.id.activity_low);
            waitForConnection(true);
            await(access.child("denyWrite").setValue(true));
            tap(R.id.save_profile);
            awaitText(R.string.profile_save_denied);
            captureForUiReview(context, "profile-write-denied", R.id.save_profile);
            assertFalse(await(UserDatabase.hasCurrentProfile(auth)));
            await(access.child("denyWrite").removeValue());
            tap(R.id.save_profile);
            awaitText(R.string.startup_empty_state);
            assertTrue(await(UserDatabase.hasCurrentProfile(auth)));
            tap(R.id.sign_out);
            awaitText(R.string.login_title);
        } finally {
            stopDemo(demo);
        }
    }

    private static FirebaseApp startDemo(Context context) {
        assumeTrue("Explicit opt-in for localhost Firebase emulators", "true".equals(
                InstrumentationRegistry.getArguments().getString("stepwiseLocalFirebase")));
        if (!FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp current = FirebaseApp.getInstance();
            if ("demo-stepwise".equals(current.getOptions().getProjectId())) {
                FirebaseDatabase.getInstance(current).goOnline();
                return current;
            }
            current.delete();
        }
        FirebaseApp demo = FirebaseApp.initializeApp(context, new FirebaseOptions.Builder()
                .setProjectId("demo-stepwise")
                .setApplicationId("1:1234567890:android:1234567890abcdef")
                .setApiKey("demo-api-key")
                .setDatabaseUrl("https://demo-stepwise-default-rtdb.firebaseio.com")
                .build());
        FirebaseAuth auth = FirebaseAuth.getInstance(demo);
        FirebaseDatabase database = FirebaseDatabase.getInstance(demo);
        auth.useEmulator("127.0.0.1", 9099);
        database.useEmulator("127.0.0.1", 9000);
        return demo;
    }

    private static void stopDemo(FirebaseApp app) {
        FirebaseAuth.getInstance(app).signOut();
        FirebaseDatabase.getInstance(app).goOffline();
    }

    private static <T> T await(Task<T> task) throws Exception {
        return Tasks.await(task, 15, TimeUnit.SECONDS);
    }

    private static void waitForConnection(boolean expected) throws Exception {
        CountDownLatch stateReached = new CountDownLatch(1);
        DatabaseReference ref = UserDatabase.connectionStatus();
        ValueEventListener listener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (Boolean.TRUE.equals(snapshot.getValue(Boolean.class)) == expected) {
                    stateReached.countDown();
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
            }
        };
        ref.addValueEventListener(listener);
        try {
            assertTrue("Unexpected RTDB connection state", stateReached.await(12, TimeUnit.SECONDS));
        } finally {
            ref.removeEventListener(listener);
        }
    }

    private static void assertFieldError(int id) {
        withView(id, view -> assertNotNull(((TextInputLayout) view).getError()));
    }

    private static void assertText(int id, String text) {
        withView(id, view -> assertEquals(text, ((TextView) view).getText().toString()));
    }

    private static void type(int id, String value) {
        withView(id, view -> ((EditText) view).setText(value));
    }

    private static void tap(int id) {
        withView(id, view -> {
            assertTrue("Action must be enabled", view.isEnabled());
            view.performClick();
        });
    }

    private static void pressSaveTwice() {
        withView(R.id.save_profile, view -> {
            view.performClick();
            assertFalse(view.isEnabled());
            view.performClick();
        });
    }

    private static void pressBack() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(
                () -> resumedActivity().getOnBackPressedDispatcher().onBackPressed());
    }

    private static ComponentActivity resumedActivity() {
        for (Activity activity : ActivityLifecycleMonitorRegistry.getInstance()
                .getActivitiesInStage(Stage.RESUMED)) {
            if (activity instanceof ComponentActivity) {
                return (ComponentActivity) activity;
            }
        }
        throw new AssertionError("Expected a resumed StepWise activity");
    }

    private static void withView(int id, Consumer<View> operation) {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            try {
                View view = resumedActivity().findViewById(id);
                assertNotNull("Expected StepWise view", view);
                operation.accept(view);
            } catch (RuntimeException | AssertionError error) {
                failure.set(error);
            }
        });
        if (failure.get() != null) {
            throw new AssertionError("Could not exercise view " + id, failure.get());
        }
    }

    private static void captureForUiReview(Context context, String name, int action)
            throws IOException, TimeoutException {
        if (!"true".equals(InstrumentationRegistry.getArguments().getString("stepwiseUiCapture"))) {
            return;
        }
        File directory = new File(context.getFilesDir(), "stepwise-ui-captures");
        if (!directory.isDirectory() && !directory.mkdirs()) {
            throw new IOException("Could not create UI capture directory");
        }
        UiAutomation automation = InstrumentationRegistry.getInstrumentation().getUiAutomation();
        automation.waitForIdle(500, 5000);
        revealAction(action);
        SystemClock.sleep(300);
        automation.waitForIdle(500, 5000);
        // Capture in the device's current orientation, including its system bars.
        ParcelFileDescriptor capture = automation.executeShellCommand("screencap -p");
        try (ParcelFileDescriptor.AutoCloseInputStream input =
                     new ParcelFileDescriptor.AutoCloseInputStream(capture);
             FileOutputStream output = new FileOutputStream(new File(directory, name + ".png"))) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }
            if (output.getChannel().size() == 0) {
                throw new IOException("Could not save UI capture");
            }
        }
    }

    private static void revealAction(int action) {
        withView(action, view -> {
            boolean compactSave = action == R.id.save_profile
                    && view.getResources().getConfiguration().screenWidthDp < 360;
            Rect visible = new Rect();
            if (!compactSave && view.getGlobalVisibleRect(visible) && visible.height() == view.getHeight()) {
                return;
            }
            View parent = (View) view.getParent();
            while (!(parent instanceof ScrollView)) {
                parent = (View) parent.getParent();
            }
            ScrollView scroll = (ScrollView) parent;
            if (compactSave) {
                scroll.scrollTo(0, scroll.getChildAt(0).getHeight());
                return;
            }
            Rect bounds = new Rect();
            view.getDrawingRect(bounds);
            scroll.offsetDescendantRectToMyCoords(view, bounds);
            scroll.scrollTo(0, bounds.top - scroll.getPaddingTop());
        });
    }

    private static FirebaseUser createFixtureSession(FirebaseAuth auth) throws Exception {
        String address = "fixture-" + UUID.randomUUID() + "@example.invalid";
        return Tasks.await(auth.createUserWithEmailAndPassword(address, "LocalFixtureOnly"),
                15, TimeUnit.SECONDS).getUser();
    }

    private static void openFromLauncher(Context context) {
        context.startActivity(new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setClass(context, LoginActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
    }

    private static void awaitText(int... textResources) {
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        String[] expected = new String[textResources.length];
        for (int i = 0; i < textResources.length; i++) {
            expected[i] = instrumentation.getTargetContext().getString(textResources[i]);
        }
        long deadline = SystemClock.uptimeMillis() + 20_000;
        AtomicBoolean visible = new AtomicBoolean();
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                for (Activity candidate : ActivityLifecycleMonitorRegistry.getInstance()
                        .getActivitiesInStage(Stage.RESUMED)) {
                    View decor = candidate.getWindow().getDecorView();
                    if (decor.hasWindowFocus() && containsText(decor, expected)) {
                        visible.set(true);
                    }
                }
            });
            if (visible.get()) {
                return;
            }
            SystemClock.sleep(250);
        }
        throw new AssertionError("Expected visible text " + expected[0]);
    }

    private static boolean containsText(View view, String[] expected) {
        if (!view.isShown()) {
            return false;
        }
        if (view instanceof TextView) {
            String value = ((TextView) view).getText().toString();
            for (String text : expected) {
                if (text.equals(value)) {
                    return true;
                }
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (containsText(group.getChildAt(i), expected)) {
                    return true;
                }
            }
        }
        return false;
    }
}
