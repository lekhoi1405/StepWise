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
import org.json.JSONObject;

@RunWith(AndroidJUnit4.class)
public class AiChatSmokeTest {
    @Test public void sendShowsConsentWithoutSending() {
        assertNotNull(FirebaseAuth.getInstance().getCurrentUser());
        Intent intent = new Intent(InstrumentationRegistry.getInstrumentation().getTargetContext(),
                AiChatActivity.class);
        try (ActivityScenario<AiChatActivity> ignored = ActivityScenario.launch(intent)) {
            onView(withId(R.id.chat_input)).perform(replaceText("Tôi nên vận động thế nào?"));
            onView(withId(R.id.chat_send)).perform(click());
            onView(withText(R.string.chat_context_consent)).check(matches(isDisplayed()));
            int count = AiChatSession.messages.size();
            onView(withText(android.R.string.cancel)).perform(click());
            assertTrue(!AiChatSession.pending);
            assertTrue(AiChatSession.messages.size() == count);
        }
    }

    @Test public void errorKeepsEarlierMessages() {
        assertNotNull(FirebaseAuth.getInstance().getCurrentUser());
        Intent intent = new Intent(InstrumentationRegistry.getInstrumentation().getTargetContext(), AiChatActivity.class);
        try (ActivityScenario<AiChatActivity> scenario = ActivityScenario.launch(intent)) {
            scenario.onActivity(activity -> {
                AiChatSession.messages.add(new AiChatSession.Message(false, "Tin thử trước lỗi", false));
                AiChatSession.error = true;
            });
            scenario.moveToState(Lifecycle.State.CREATED);
            scenario.moveToState(Lifecycle.State.RESUMED);
            onView(withText("AI: Tin thử trước lỗi")).check(matches(isDisplayed()));
            onView(withText(R.string.chat_error)).check(matches(isDisplayed()));
            scenario.onActivity(activity -> { AiChatSession.messages.clear(); AiChatSession.error = false; });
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

    @Test public void partialDataAndNumericGoalRemainVisible() throws Exception {
        JSONObject summary = new JSONObject().put("summary_day", java.time.LocalDate.now(
                java.time.ZoneId.of("Asia/Ho_Chi_Minh")).toString())
                .put("observed_steps_last_7_days", new JSONObject().put("fixture", 5250))
                .put("goal_states", new JSONObject().put("steps", "active"));
        android.content.Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        AiChatSession.Message answer = AiChatSession.messageFromResponse(context,
                "{\"answer\":\"Bạn đã ghi nhận 5250 bước; hãy duy trì phù hợp.\",\"goal\":null}", summary);
        assertTrue(answer.text.contains("5250"));
        assertTrue(!answer.goal);
        AiChatSession.Message proposal = AiChatSession.messageFromResponse(context,
                "{\"answer\":\"Bạn có thể chọn mục tiêu thấp hơn.\",\"goal\":{\"metric\":\"steps\",\"period\":\"daily\",\"unit\":\"steps\",\"value\":3000}}", summary);
        assertTrue(proposal.text.contains("3000"));
        assertTrue(proposal.goal);
        assertNotNull(proposal.proposal);
        assertTrue(proposal.proposal.target == 3000);
    }

    @Test public void rejectsInvalidStructuredGoalFixtures() {
        String prefix = "{\"answer\":\"Thử\",\"goal\":";
        assertThrows(Exception.class, () -> AiChatSession.checkedResponse(prefix + "{\"metric\":\"steps\",\"period\":\"daily\",\"unit\":\"km\",\"value\":3000}}"));
        assertThrows(Exception.class, () -> AiChatSession.checkedResponse(prefix + "{\"metric\":\"steps\",\"period\":\"daily\",\"unit\":\"steps\",\"value\":\"3000\"}}"));
        assertThrows(Exception.class, () -> AiChatSession.checkedResponse(prefix + "{\"metric\":\"steps\",\"period\":\"daily\",\"unit\":\"steps\",\"value\":0}}"));
        assertThrows(Exception.class, () -> AiChatSession.checkedResponse(prefix + "{\"metric\":\"distance\",\"period\":\"weekly\",\"unit\":\"km\",\"value\":-1}}"));
        assertThrows(Exception.class, () -> AiChatSession.checkedResponse(prefix + "[]}"));
    }
}
