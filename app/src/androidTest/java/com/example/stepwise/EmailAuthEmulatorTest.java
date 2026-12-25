package com.example.stepwise;

import static org.junit.Assert.*;
import android.content.Context;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Chỉ chạy khi được yêu cầu rõ và Auth Emulator đã kết nối qua adb reverse. */
@RunWith(AndroidJUnit4.class)
public class EmailAuthEmulatorTest {
    @Test public void verifiesEmailBeforeGateAllowsAccess() throws Exception {
        String enabled = InstrumentationRegistry.getArguments().getString("stepwiseAuthEmulator");
        org.junit.Assume.assumeTrue("true".equals(enabled));
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        FirebaseOptions options = new FirebaseOptions.Builder().setApplicationId("1:123456789:android:fixture")
                .setApiKey("fixture-key").setProjectId("demo-stepwise").build();
        FirebaseApp app = FirebaseApp.initializeApp(context, options, "stepwise-email-fixture");
        FirebaseAuth auth = FirebaseAuth.getInstance(app);
        auth.useEmulator("127.0.0.1", 9099);
        String email = "fixture-" + System.currentTimeMillis() + "@example.test";
        String password = "Fixture-password-123";
        try {
            FirebaseUser user = Tasks.await(auth.createUserWithEmailAndPassword(email, password), 20, TimeUnit.SECONDS).getUser();
            assertNotNull(user);
            assertEquals(EmailVerificationGate.Result.UNVERIFIED, check(user));
            Tasks.await(user.sendEmailVerification(), 20, TimeUnit.SECONDS);
            Tasks.await(user.sendEmailVerification(), 20, TimeUnit.SECONDS);
            String code = verificationCode(email);
            assertNotNull(code);
            Tasks.await(auth.applyActionCode(code), 20, TimeUnit.SECONDS);
            assertEquals(EmailVerificationGate.Result.ALLOWED, check(user));
            auth.signOut();
            assertNull(auth.getCurrentUser());
            try {
                Tasks.await(auth.signInWithEmailAndPassword(email, "wrong-password"), 20, TimeUnit.SECONDS);
                fail("Invalid credentials must fail");
            } catch (java.util.concurrent.ExecutionException expected) { /* expected */ }
            FirebaseUser again = Tasks.await(auth.signInWithEmailAndPassword(email, password), 20, TimeUnit.SECONDS).getUser();
            assertNotNull(again);
            assertEquals(EmailVerificationGate.Result.ALLOWED, check(again));
            Tasks.await(auth.sendPasswordResetEmail(email), 20, TimeUnit.SECONDS);
        } finally {
            auth.signOut();
            app.delete();
        }
    }

    private EmailVerificationGate.Result check(FirebaseUser user) throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<EmailVerificationGate.Result> result = new AtomicReference<>();
        EmailVerificationGate.check(user, value -> { result.set(value); done.countDown(); });
        assertTrue(done.await(30, TimeUnit.SECONDS));
        return result.get();
    }

    static String verificationCode(String email) throws Exception {
        try (Socket socket = new Socket("127.0.0.1", 9099)) {
            socket.setSoTimeout(10000);
            socket.getOutputStream().write(("GET /emulator/v1/projects/demo-stepwise/oobCodes HTTP/1.0\r\n"
                    + "Host: localhost\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            InputStream input = socket.getInputStream();
            byte[] chunk = new byte[2048];
            for (int n; (n = input.read(chunk)) != -1;) bytes.write(chunk, 0, n);
            String response = bytes.toString("UTF-8");
            int body = response.indexOf("\r\n\r\n");
            if (body < 0) return null;
            JSONArray codes = new JSONObject(response.substring(body + 4)).getJSONArray("oobCodes");
            for (int i = codes.length() - 1; i >= 0; i--) {
                JSONObject item = codes.getJSONObject(i);
                if (email.equals(item.optString("email")) && "VERIFY_EMAIL".equals(item.optString("requestType")))
                    return item.optString("oobCode", null);
            }
            return null;
        }
    }
}
