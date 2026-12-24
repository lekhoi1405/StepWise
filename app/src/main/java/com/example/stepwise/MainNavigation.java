package com.example.stepwise;

import android.content.Intent;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import java.util.function.BooleanSupplier;

/** Điều hướng giữa các màn hình chính; không thay đổi dữ liệu vận động. */
final class MainNavigation {
    private MainNavigation() {}

    static void setup(AppCompatActivity activity, BottomNavigationView bar, int selected,
                      boolean confirmLeaving, BooleanSupplier busy) {
        bar.setSelectedItemId(selected);
        bar.setOnItemSelectedListener(item -> {
            int destination = item.getItemId();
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
                else if (destination == R.id.nav_profile) intent = ProfileActivity.editIntent(activity, current.getUid());
                else return;
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                activity.startActivity(intent);
                if (!(activity instanceof MainActivity)) activity.finish();
            };
            if (confirmLeaving) {
                new MaterialAlertDialogBuilder(activity).setTitle(R.string.nav_discard_title)
                        .setMessage(R.string.nav_discard_message)
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(R.string.nav_discard_action, (dialog, which) -> navigate.run()).show();
            } else navigate.run();
            return false;
        });
    }
}
