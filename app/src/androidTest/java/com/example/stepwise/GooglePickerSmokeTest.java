package com.example.stepwise;

import static org.junit.Assert.*;
import android.os.CancellationSignal;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.GetCredentialException;
import androidx.core.content.ContextCompat;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Mở trình chọn, không chọn tài khoản và không trao credential cho Firebase. */
@RunWith(AndroidJUnit4.class)
public class GooglePickerSmokeTest {
    @Test public void googleCredentialPickerOpens() throws Exception {
        CancellationSignal cancel = new CancellationSignal();
        try (ActivityScenario<TrackActivity> scenario = ActivityScenario.launch(TrackActivity.class)) {
            scenario.onActivity(activity -> {
                int id = activity.getResources().getIdentifier("default_web_client_id", "string", activity.getPackageName());
                assertNotEquals(0, id);
                GetCredentialRequest request = new GetCredentialRequest.Builder()
                        .addCredentialOption(new GetSignInWithGoogleOption.Builder(activity.getString(id)).build()).build();
                CredentialManager.create(activity).getCredentialAsync(activity, request, cancel,
                        ContextCompat.getMainExecutor(activity), new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                            @Override public void onResult(GetCredentialResponse ignored) { }
                            @Override public void onError(GetCredentialException ignored) { }
                        });
            });
            boolean shown = false;
            long deadline = SystemClock.uptimeMillis() + 15000;
            while (SystemClock.uptimeMillis() < deadline) {
                AccessibilityNodeInfo root = InstrumentationRegistry.getInstrumentation().getUiAutomation().getRootInActiveWindow();
                if (root != null && "com.google.android.gms".contentEquals(root.getPackageName())) {
                    shown = true;
                    break;
                }
                SystemClock.sleep(250);
            }
            assertTrue("Google account picker did not open", shown);
        } finally {
            cancel.cancel();
        }
    }
}
