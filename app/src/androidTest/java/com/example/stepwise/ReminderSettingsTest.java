package com.example.stepwise;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isChecked;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.hamcrest.Matchers.not;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assume.assumeFalse;

import android.content.Context;
import android.content.Intent;
import android.widget.TimePicker;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class ReminderSettingsTest {
    @Test public void cancellingTimePickerDoesNotEnableReminder() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        assertNotNull(user);
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assumeFalse(ReminderManager.enabled(context, user.getUid()));
        try (ActivityScenario<SettingsActivity> ignored =
                     ActivityScenario.launch(new Intent(context, SettingsActivity.class))) {
            onView(withId(R.id.settings_reminder)).perform(click());
            onView(isAssignableFrom(TimePicker.class)).check(matches(isDisplayed()));
            pressBack();
            onView(withId(R.id.settings_reminder)).check(matches(not(isChecked())));
        }
    }
}
