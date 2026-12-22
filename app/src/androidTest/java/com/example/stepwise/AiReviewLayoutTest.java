package com.example.stepwise;

import static org.junit.Assert.assertEquals;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.stepwise.databinding.ViewStepwiseReviewBinding;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class AiReviewLayoutTest {
    @Test public void ruleAndAiControlsAreVisible() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            ContextThemeWrapper context = new ContextThemeWrapper(
                    InstrumentationRegistry.getInstrumentation().getTargetContext(), R.style.Theme_StepWise);
            ViewStepwiseReviewBinding binding = ViewStepwiseReviewBinding.inflate(LayoutInflater.from(context));
            assertEquals(View.VISIBLE, binding.reviewText.getVisibility());
            assertEquals(View.VISIBLE, binding.reviewAiText.getVisibility());
            assertEquals(View.VISIBLE, binding.reviewAiButton.getVisibility());
        });
    }
}
