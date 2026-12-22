package com.example.stepwise;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertThrows;

import android.content.Intent;
import androidx.lifecycle.Lifecycle;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.firebase.auth.FirebaseAuth;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class AiChatSmokeTest {
    @Test public void sendShowsConsentWithoutSending() {
        assertNotNull(FirebaseAuth.getInstance().getCurrentUser());
        Intent intent = new Intent(InstrumentationRegistry.getInstrumentation().getTargetContext(),
                AiChatActivity.class);
        try (ActivityScenario<AiChatActivity> ignored = ActivityScenario.launch(intent)) {
            onView(withId(R.id.chat_input)).perform(replaceText("Tôi nên vận động thế nào?"));
            onView(withId(R.id.chat_send)).perform(click());
            onView(withText(R.string.chat_consent)).check(matches(isDisplayed()));
        }
    }

    @Test public void fixtureMessageSurvivesBackgroundWithinProcess() {
        assertNotNull(FirebaseAuth.getInstance().getCurrentUser());
        Intent intent = new Intent(InstrumentationRegistry.getInstrumentation().getTargetContext(),
                AiChatActivity.class);
        try (ActivityScenario<AiChatActivity> scenario = ActivityScenario.launch(intent)) {
            scenario.onActivity(activity -> AiChatSession.messages.add(
                    new AiChatSession.Message(false, "Nội dung thử", false)));
            scenario.moveToState(Lifecycle.State.CREATED);
            scenario.moveToState(Lifecycle.State.RESUMED);
            onView(withText("AI: Nội dung thử")).check(matches(isDisplayed()));
            scenario.onActivity(activity -> AiChatSession.messages.clear());
        }
    }

    @Test public void clearsFixtureSessionAndPendingState() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            AiChatSession.messages.add(new AiChatSession.Message(true, "Dữ liệu thử", false));
            AiChatSession.pending = true;
            AiChatSession.clear();
            assertTrue(AiChatSession.messages.isEmpty());
            assertTrue(!AiChatSession.pending);
        });
    }

    @Test public void acceptsValidResponseAndRejectsMalformedFixture() throws Exception {
        assertNotNull(AiChatSession.checkedResponse("{\"answer\":\"Gợi ý nhẹ nhàng\",\"goal\":null}"));
        assertThrows(Exception.class, () -> AiChatSession.checkedResponse("not json"));
        assertThrows(Exception.class, () -> AiChatSession.checkedResponse("{\"answer\":\"OK\"}"));
        assertThrows(Exception.class, () -> AiChatSession.checkedResponse(
                "{\"answer\":\"OK\",\"goal\":{\"metric\":\"steps\",\"value\":-1}}"));
    }
}
