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
}