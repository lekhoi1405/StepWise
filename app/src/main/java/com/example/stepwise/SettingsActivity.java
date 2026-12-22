package com.example.stepwise;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.stepwise.databinding.ActivitySettingsBinding;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.util.ArrayList;
import java.util.List;

public class SettingsActivity extends AppCompatActivity {
    private static final String[] BRANCHES = {"runs", "steps", "goals", "reviews", "profile"};

    private ActivitySettingsBinding binding;
    private FirebaseAuth auth;
    private String uid;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySettingsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        auth = FirebaseAuth.getInstance();
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            finish();
            return;
        }
        uid = user.getUid();
        binding.settingsUnit.check(Units.isMile(this) ? R.id.unit_mile : R.id.unit_km);
        binding.settingsUnit.addOnButtonCheckedListener((group, id, checked) -> {
            if (!checked) {
                return;
            }
            String unit = id == R.id.unit_mile ? "mile" : "km";
            Units.save(this, unit);
            UserDatabase.setDisplayUnit(auth, uid, unit);
        });
        binding.settingsDelete.setOnClickListener(view -> chooseData());
        binding.settingsDeleteAccount.setOnClickListener(view -> confirmDeleteAccount());
        binding.settingsBack.setOnClickListener(view -> finish());
    }

    private void chooseData() {
        TrackingService.Snapshot snapshot = TrackingService.lastSnapshot();
        if (snapshot != null && snapshot.running) {
            binding.settingsStatus.setText(R.string.settings_delete_busy);
            return;
        }
        String[] labels = {
                getString(R.string.delete_runs), getString(R.string.delete_steps),
                getString(R.string.delete_goals), getString(R.string.delete_reviews),
                getString(R.string.delete_profile)};
        boolean[] checked = new boolean[BRANCHES.length];
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.settings_delete_title)
                .setMultiChoiceItems(labels, checked, (dialog, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton(R.string.settings_delete_next, (dialog, which) -> confirm(labels, checked))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void confirm(String[] labels, boolean[] checked) {
        List<String> branches = new ArrayList<>();
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < BRANCHES.length; i++) {
            if (checked[i]) {
                branches.add(BRANCHES[i]);
                if (names.length() > 0) {
                    names.append(", ");
                }
                names.append(labels[i]);
            }
        }
        if (branches.isEmpty()) {
            Toast.makeText(this, R.string.settings_delete_none, Toast.LENGTH_SHORT).show();
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setMessage(getString(R.string.settings_delete_confirm, names))
                .setPositiveButton(R.string.settings_delete_go, (dialog, which) -> delete(branches))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void delete(List<String> branches) {
        boolean deletesProfile = branches.contains("profile");
        binding.settingsDelete.setEnabled(false);
        binding.settingsStatus.setText(R.string.settings_deleting);
        UserDatabase.deleteBranches(auth, uid, branches).addOnCompleteListener(task -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            binding.settingsDelete.setEnabled(true);
            if (!task.isSuccessful()) {
                binding.settingsStatus.setText(R.string.settings_delete_failed);
                return;
            }
            binding.settingsStatus.setText(R.string.settings_deleted);
            if (deletesProfile) {
                // Mở lại từ đầu để app yêu cầu nhập hồ sơ mới
                startActivity(new Intent(this, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK));
                finish();
            }
        });
    }
    private void confirmDeleteAccount() {
        TrackingService.Snapshot snapshot = TrackingService.lastSnapshot();
        if (snapshot != null && snapshot.running) {
            binding.settingsStatus.setText(R.string.settings_delete_busy);
            return;
        }
        FirebaseUser user = auth.getCurrentUser();
        if (user == null || !uid.equals(user.getUid())) {
            return;
        }
        // Kiểm tra phiên đăng nhập có mới không (trong 5 phút) để tránh lỗi đòi xác thực lại sau khi đã xóa DB
        long lastSignIn = user.getMetadata() == null ? 0 : user.getMetadata().getLastSignInTimestamp();
        if (System.currentTimeMillis() - lastSignIn > 5 * 60 * 1000L) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle("Cần xác thực lại")
                    .setMessage("Để bảo mật, vui lòng đăng xuất rồi đăng nhập lại trước khi xóa tài khoản.")
                    .setPositiveButton("Đăng xuất ngay", (d, w) -> {
                        AiChatSession.clear();
                        auth.signOut();
                        LoginViewModel.clearCredentials(this);
                        startActivity(LoginActivity.newTask(this));
                        finish();
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle("Xóa vĩnh viễn tài khoản")
                .setMessage("Toàn bộ dữ liệu buổi chạy, bước chân, mục tiêu và tài khoản sẽ bị xóa vĩnh viễn. Bạn có chắc không?")
                .setPositiveButton("Xóa tài khoản", (d, w) -> performDeleteAccount(user))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void performDeleteAccount(FirebaseUser user) {
        binding.settingsDelete.setEnabled(false);
        binding.settingsDeleteAccount.setEnabled(false);
        binding.settingsStatus.setText("Đang xóa dữ liệu và tài khoản...");
        // 1. Xóa nhánh dữ liệu users/{uid} trước
        UserDatabase.userRoot(auth, uid).removeValue().addOnCompleteListener(dbTask -> {
            if (isFinishing() || isDestroyed()) return;
            if (!dbTask.isSuccessful()) {
                binding.settingsDelete.setEnabled(true);
                binding.settingsDeleteAccount.setEnabled(true);
                binding.settingsStatus.setText("Không xóa được dữ liệu, vui lòng thử lại.");
                return;
            }
            // 2. Xóa tài khoản trên Firebase Auth
            user.delete().addOnCompleteListener(authTask -> {
                if (isFinishing() || isDestroyed()) return;
                if (authTask.isSuccessful()) {
                    AiChatSession.clear();
                    LoginViewModel.clearCredentials(this);
                    Toast.makeText(this, "Đã xóa tài khoản thành công.", Toast.LENGTH_SHORT).show();
                    startActivity(LoginActivity.newTask(this));
                    finish();
                } else {
                    binding.settingsDelete.setEnabled(true);
                    binding.settingsDeleteAccount.setEnabled(true);
                    if (authTask.getException() instanceof com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException) {
                        binding.settingsStatus.setText("Phiên đăng nhập đã cũ. Hãy đăng xuất và đăng nhập lại để hoàn tất xóa tài khoản.");
                    } else {
                        binding.settingsStatus.setText("Không xóa được tài khoản Auth, vui lòng thử lại.");
                    }
                }
            });
        });
    }
}