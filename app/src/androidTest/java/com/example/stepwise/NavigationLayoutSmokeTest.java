package com.example.stepwise;

import static org.junit.Assert.*;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Đo layout điều hướng độc lập, không truy cập Firebase. */
@RunWith(AndroidJUnit4.class)
public class NavigationLayoutSmokeTest {
    @Test public void measuresNavigationWithoutClippingTouchAreas() {
        try (ActivityScenario<TrackActivity> scenario = ActivityScenario.launch(TrackActivity.class)) {
            scenario.onActivity(activity -> {
                View nav = activity.getLayoutInflater().inflate(R.layout.view_stepwise_navigation, null);
                MainNavigation.allowWrappedLabels(nav);
                int width = activity.getResources().getDisplayMetrics().widthPixels;
                nav.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                nav.layout(0, 0, width, nav.getMeasuredHeight());
                View run = nav.findViewById(R.id.nav_run);
                assertEquals(activity.getString(R.string.run_start), run.getContentDescription().toString());
                assertEquals("Run control must not contain a text label", 1, ((ViewGroup) run).getChildCount());
                int[] ids = {R.id.nav_home, R.id.nav_goals, R.id.nav_weather, R.id.nav_run,
                        R.id.nav_history, R.id.nav_profile, R.id.nav_settings};
                int previousRight = 0;
                float density = activity.getResources().getDisplayMetrics().density;
                Bundle metrics = new Bundle();
                metrics.putString("nav_height_dp", String.valueOf(Math.round(nav.getHeight() / density)));
                for (int id : ids) {
                    View target = nav.findViewById(id);
                    assertNotNull(target);
                    assertTrue("Touch target must have a usable height", target.getHeight() >= Math.round(48 * density));
                    int left = 0;
                    for (View view = target; view != nav; view = (View) view.getParent()) left += view.getLeft();
                    assertTrue("Touch targets overlap", left >= previousRight - 1);
                    assertTrue("Touch target extends past screen", left + target.getWidth() <= width + 1);
                    previousRight = left + target.getWidth();
                    metrics.putString(activity.getResources().getResourceEntryName(id),
                            Math.round(target.getWidth() / density) + "x" + Math.round(target.getHeight() / density));
                    if (target instanceof ViewGroup) checkLabels((ViewGroup) target, metrics);
                }
                com.google.android.material.bottomnavigation.BottomNavigationView left = nav.findViewById(R.id.bottom_navigation);
                com.google.android.material.bottomnavigation.BottomNavigationView right = nav.findViewById(R.id.bottom_navigation_end);
                for (int id : new int[]{R.id.nav_home, R.id.nav_goals, R.id.nav_weather,
                        R.id.nav_history, R.id.nav_profile, R.id.nav_settings}) {
                    (id == R.id.nav_home || id == R.id.nav_goals || id == R.id.nav_weather ? left : right)
                            .setSelectedItemId(id);
                    nav.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                    nav.layout(0, 0, width, nav.getMeasuredHeight());
                    checkLabels((ViewGroup) nav.findViewById(id), metrics);
                }
                InstrumentationRegistry.getInstrumentation().sendStatus(0, metrics);
                assertNull("Navigation label is clipped: " + metrics.getString("label_clipped"),
                        metrics.getString("label_clipped"));
            });
        }
    }

    private static void checkLabels(ViewGroup group, Bundle metrics) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) continue;
            if (child instanceof TextView) {
                TextView text = (TextView) child;
                if (text.getLayout() != null && text.getLayout().getLineCount() > 0
                        && (text.getLayout().getEllipsisCount(0) > 0
                        || text.getLayout().getLineWidth(0) > text.getWidth() - text.getPaddingLeft() - text.getPaddingRight() + 1
                        || text.getLayout().getLineBottom(text.getLayout().getLineCount() - 1) > text.getHeight() - text.getPaddingTop() - text.getPaddingBottom() + 1)) {
                    metrics.putString("label_clipped", metrics.getString("label_clipped", "") + " " + text.getText());
                }
            }
            if (child instanceof ViewGroup) checkLabels((ViewGroup) child, metrics);
        }
    }
}
