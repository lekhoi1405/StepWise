package com.example.stepwise;

import static org.junit.Assert.*;
import android.text.method.PasswordTransformationMethod;
import android.view.View;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.example.stepwise.databinding.ActivityLoginBinding;
import com.google.android.material.textfield.TextInputLayout;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Kiểm tra form và đầu vào độc lập, không đăng nhập Firebase thật. */
@RunWith(AndroidJUnit4.class)
public class EmailLoginLayoutTest {
    @Test public void validatesFieldsAndPasswordToggles() {
        assertFalse(EmailAuthInput.email(""));
        assertFalse(EmailAuthInput.email("khong-phai-email"));
        assertTrue(EmailAuthInput.email("fixture@example.test"));
        assertFalse(EmailAuthInput.password("", false));
        assertFalse(EmailAuthInput.password("12345", true));
        assertTrue(EmailAuthInput.password("123456", true));
        assertFalse(EmailAuthInput.matches("123456", ""));
        assertFalse(EmailAuthInput.matches("123456", "654321"));
        assertTrue(EmailAuthInput.matches("123456", "123456"));
        try (ActivityScenario<TrackActivity> scenario = ActivityScenario.launch(TrackActivity.class)) {
            scenario.onActivity(activity -> {
                ActivityLoginBinding view = ActivityLoginBinding.inflate(activity.getLayoutInflater());
                activity.setContentView(view.getRoot());
                assertEquals(View.GONE, view.facebookSignIn.getVisibility());
                assertEquals(View.VISIBLE, view.googleSignIn.getVisibility());
                assertEquals(View.GONE, view.authConfirmLayout.getVisibility());
                assertFalse(view.authPassword.isSaveEnabled());
                assertFalse(view.authConfirm.isSaveEnabled());
                checkToggle(view.authPasswordLayout, view.authPassword);
                view.authConfirmLayout.setVisibility(View.VISIBLE);
                checkToggle(view.authConfirmLayout, view.authConfirm);
                assertNotNull(view.authBack);
                assertNotNull(view.authRegister);
                assertNotNull(view.authReset);
            });
        }
    }

    private void checkToggle(TextInputLayout layout, android.widget.EditText input) {
        input.setText("fixture-password");
        assertTrue(input.getTransformationMethod() instanceof PasswordTransformationMethod);
        View toggle = layout.findViewById(com.google.android.material.R.id.text_input_end_icon);
        assertNotNull(toggle);
        toggle.performClick();
        assertFalse(input.getTransformationMethod() instanceof PasswordTransformationMethod);
        toggle.performClick();
        assertTrue(input.getTransformationMethod() instanceof PasswordTransformationMethod);
    }
}
