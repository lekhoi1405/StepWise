package com.example.stepwise;

import android.content.Intent;
import android.content.res.ColorStateList;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import java.util.function.BooleanSupplier;

/** Một thanh gồm hai nhóm đích và hành động chạy ở giữa. */
final class MainNavigation {
    private MainNavigation() {}

    static void setup(AppCompatActivity activity, BottomNavigationView left, int selected,
                      boolean confirmLeaving, BooleanSupplier busy) {
        BottomNavigationView right = activity.findViewById(R.id.bottom_navigation_end);
        // Activity đã chừa vùng hệ thống; tránh Material cộng thêm inset đáy lần hai.
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(left, (view, insets) -> insets);
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(right, (view, insets) -> insets);
        allowWrappedLabels(activity.findViewById(R.id.nav_container));
        boolean leftActive = selected == R.id.nav_home || selected == R.id.nav_goals || selected == R.id.nav_weather;
        boolean rightActive = selected == R.id.nav_history || selected == R.id.nav_profile || selected == R.id.nav_settings;
        if (leftActive) left.setSelectedItemId(selected);
        if (rightActive) right.setSelectedItemId(selected);
        int muted = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, 0xff666666);
        if (!leftActive) mute(left, muted);
        if (!rightActive) mute(right, muted);
        activity.findViewById(R.id.nav_run).setSelected(selected == R.id.nav_run);
        java.util.function.IntPredicate open = destination -> {
            if (destination == selected) return true;
            if (busy != null && busy.getAsBoolean()) return false;
            FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
            if (user == null) return false;
            Runnable navigate = () -> {
                FirebaseUser current = FirebaseAuth.getInstance().getCurrentUser();
                if (current == null || !current.getUid().equals(user.getUid())) return;
                Intent intent;
                if (destination == R.id.nav_home) intent = new Intent(activity, MainActivity.class);
                else if (destination == R.id.nav_goals) intent = new Intent(activity, GoalActivity.class);
                else if (destination == R.id.nav_history) intent = new Intent(activity, HistoryActivity.class);
                else if (destination == R.id.nav_weather) intent = new Intent(activity, WeatherActivity.class);
                else if (destination == R.id.nav_profile) intent = ProfileActivity.editIntent(activity, current.getUid());
                else if (destination == R.id.nav_settings) intent = new Intent(activity, SettingsActivity.class);
                else if (destination == R.id.nav_run) intent = new Intent(activity, TrackActivity.class);
                else return;
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                activity.startActivity(intent);
                if (!(activity instanceof MainActivity)
                        && !(activity instanceof ProfileActivity && destination == R.id.nav_settings)) activity.finish();
            };
            if (confirmLeaving) {
                new MaterialAlertDialogBuilder(activity).setTitle(R.string.nav_discard_title)
                        .setMessage(R.string.nav_discard_message)
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(R.string.nav_discard_action, (dialog, which) -> navigate.run()).show();
            } else navigate.run();
            return false;
        };
        left.setOnItemSelectedListener(item -> open.test(item.getItemId()));
        right.setOnItemSelectedListener(item -> open.test(item.getItemId()));
        left.setOnItemReselectedListener(item -> open.test(item.getItemId()));
        right.setOnItemReselectedListener(item -> open.test(item.getItemId()));
        activity.findViewById(R.id.nav_run).setOnClickListener(v -> open.test(R.id.nav_run));
    }
    private static void mute(BottomNavigationView bar, int color) {
        bar.setItemActiveIndicatorEnabled(false);
        bar.setItemIconTintList(ColorStateList.valueOf(color));
        bar.setItemTextColor(ColorStateList.valueOf(color));
    }

    static void allowWrappedLabels(android.view.View root) {
        int[] items = {R.id.nav_home, R.id.nav_goals, R.id.nav_weather,
                R.id.nav_history, R.id.nav_profile, R.id.nav_settings};
        int[] labels = {com.google.android.material.R.id.navigation_bar_item_small_label_view,
                com.google.android.material.R.id.navigation_bar_item_large_label_view};
        for (int item : items) {
            android.view.View destination = root.findViewById(item);
            if (destination == null) continue;
            for (int label : labels) {
                android.widget.TextView text = destination.findViewById(label);
                if (text == null) continue;
                text.setSingleLine(false);
                text.setMaxLines(2);
                text.setEllipsize(null);
                text.setGravity(android.view.Gravity.CENTER);
            }
        }
    }
}
