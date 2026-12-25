package com.example.stepwise;

import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.text.InputType;
import android.text.method.TextKeyListener;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import java.text.DecimalFormat;
import android.text.Editable;
import android.text.TextWatcher;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.lifecycle.ViewModelProvider;

import com.example.stepwise.databinding.ActivityProfileBinding;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;

import java.text.DecimalFormatSymbols;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public final class ProfileActivity extends AppCompatActivity {
    private static final String OWNER_UID = "profile_owner_uid";
    private static final String EDIT_MODE = "profile_edit_mode";

    private ActivityProfileBinding binding;
    private ProfileViewModel profile;
    private FirebaseAuth auth;
    private String uid;
    private DatabaseReference connectionStatus;
    private boolean connected;
    private boolean active;
    private boolean leaving;
    private boolean editMode;

    private final FirebaseAuth.AuthStateListener sessionListener = ignored -> {
        if (active && !ownsCurrentProfile()) {
            returnToLogin(false);
        }
    };

    private final ValueEventListener connectionListener = new ValueEventListener() {
        @Override
        public void onDataChange(@NonNull DataSnapshot snapshot) {
            updateConnection(Boolean.TRUE.equals(snapshot.getValue(Boolean.class)));
        }

        @Override
        public void onCancelled(@NonNull DatabaseError error) {
            updateConnection(false);
        }
    };

    static Intent newIntent(Context context, String checkedUid) {
        return new Intent(context, ProfileActivity.class).putExtra(OWNER_UID, checkedUid);
    }

    static Intent editIntent(Context context, String checkedUid) {
        return newIntent(context, checkedUid).putExtra(EDIT_MODE, true);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        binding = ActivityProfileBinding.inflate(getLayoutInflater());
        binding.getRoot().setVisibility(View.INVISIBLE);
        setContentView(binding.getRoot());
        View btnWeightHistory = findViewById(R.id.btnWeightHistory);
        btnWeightHistory.setOnClickListener(v -> showWeightHistory());
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (view, insets) -> {
            Insets safeArea = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            view.setPadding(safeArea.left, safeArea.top, safeArea.right, safeArea.bottom);
            return insets;
        });

        uid = getIntent().getStringExtra(OWNER_UID);
        editMode = getIntent().getBooleanExtra(EDIT_MODE, false);
        auth = FirebaseAuth.getInstance();
        profile = new ViewModelProvider(this).get(ProfileViewModel.class);
        if (!ownsCurrentProfile()) {
            returnToLogin(false);
            return;
        }
        if (editMode) {
            findViewById(R.id.nav_container).setVisibility(View.VISIBLE);
            MainNavigation.setup(this, findViewById(R.id.bottom_navigation), R.id.nav_profile,
                    true, () -> profile.saving());
        }
        connectionStatus = UserDatabase.connectionStatus();
        configureFields();
        TextWatcher bmiWatcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                updateBmi();
                updateStrideHint();
            }
        };
        binding.height.addTextChangedListener(bmiWatcher);
        binding.weight.addTextChangedListener(bmiWatcher);
        binding.strideEstimateButton.setOnClickListener(view -> estimateStride());
        binding.profileToolbar.setNavigationOnClickListener(view -> cancelSetup());
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                cancelSetup();
            }
        });
        binding.profileSignOut.setOnClickListener(view -> returnToLogin(true));
        binding.saveProfile.setOnClickListener(view -> save());
        binding.activityLevel.addOnButtonCheckedListener((group, buttonId, checked) -> {
            if (checked) {
                binding.activityLevelError.setVisibility(View.GONE);
            }
        });
        profile.state().observe(this, this::render);
        if (editMode) {
            binding.profileToolbar.setTitle(R.string.profile_edit_title);
            if (savedInstanceState == null) {
                prefillProfile();
            }
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (!ownsCurrentProfile()) {
            returnToLogin(false);
            return;
        }
        active = true;
        auth.addAuthStateListener(sessionListener);
        connectionStatus.addValueEventListener(connectionListener);
        render(profile.state().getValue());
    }

    @Override
    protected void onStop() {
        if (active) {
            active = false;
            connected = false;
            binding.getRoot().setVisibility(View.INVISIBLE);
            auth.removeAuthStateListener(sessionListener);
            connectionStatus.removeEventListener(connectionListener);
        }
        super.onStop();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (ownsCurrentProfile()) {
            outState.putString(OWNER_UID, uid);
        }
    }

    @Override
    protected void onRestoreInstanceState(@NonNull Bundle state) {
        if (ownsCurrentProfile() && uid.equals(state.getString(OWNER_UID))) {
            super.onRestoreInstanceState(state);
        }
    }

    // Giữ xử lý lịch sử của bản 485e278; giao diện stash chưa có lối vào tương ứng.
    private void showWeightHistory() {
        if (!ownsCurrentProfile()) return;
        UserDatabase.userRoot(auth, uid).child("weightHistory").get().addOnCompleteListener(task -> {
            if (!ownsCurrentProfile() || isFinishing()) return;
            StringBuilder text = new StringBuilder();
            if (task.isSuccessful()) {
                for (DataSnapshot entry : task.getResult().getChildren()) {
                    text.insert(0, entry.getKey() + ": " + entry.getValue() + " kg\n");
                }
            }
            if (task.isSuccessful() && text.length() == 0) return;
            String message = !task.isSuccessful() ? "Không tải được dữ liệu" : text.toString();
            new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                    .setTitle("Lịch sử cân nặng").setMessage(message)
                    .setPositiveButton(android.R.string.ok, null).show();
        });
    }

    private void updateBmi() {
        Locale locale = getResources().getConfiguration().getLocales().get(0);
        try {
            Number height = ProfileInput.measurement(
                    binding.height.getText(), ProfileInput.Measure.HEIGHT, locale);
            Number weight = ProfileInput.measurement(
                    binding.weight.getText(), ProfileInput.Measure.WEIGHT, locale);
            if (height != null && weight != null) {
                double meters = height.doubleValue() / 100.0;
                double bmi = weight.doubleValue() / (meters * meters);
                binding.profileBmi.setText(getString(R.string.profile_bmi,
                        String.format(locale, "%.1f", bmi)));
                binding.profileBmi.setVisibility(View.VISIBLE);
                return;
            }
        } catch (ProfileInput.Invalid ignored) {
            // Nhập chưa hợp lệ: ẩn BMI, lỗi được báo khi bấm Lưu
        }
        binding.profileBmi.setVisibility(View.GONE);
    }

    private void updateStrideHint() {
        Locale locale = getResources().getConfiguration().getLocales().get(0);
        try {
            Number height = ProfileInput.measurement(
                    binding.height.getText(), ProfileInput.Measure.HEIGHT, locale);
            if (height != null) {
                double estimate = StrideInput.estimateMeters(height.doubleValue());
                binding.strideLayout.setHelperText(
                        String.format(locale, "Ước tính từ chiều cao: %.3f m (có thể sửa tay)", estimate));
                return;
            }
        } catch (ProfileInput.Invalid ignored) {
        }
        binding.strideLayout.setHelperText(null);
    }

    private boolean ownsCurrentProfile() {
        return !leaving && UserDatabase.ownsProfile(auth, uid);
    }

    private void configureFields() {
        binding.gender.setSimpleItems(new String[] {
                getString(R.string.profile_gender_unspecified),
                getString(R.string.profile_gender_male),
                getString(R.string.profile_gender_female),
                getString(R.string.profile_gender_other)
        });
        // Keep the numeric keyboard while preserving pasted text for validation.
        configureNumber(binding.age, InputType.TYPE_CLASS_NUMBER);
        configureNumber(binding.height, InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        configureNumber(binding.weight, InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        configureNumber(binding.stride, InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        Configuration configuration = getResources().getConfiguration();
        if (configuration.screenWidthDp < 360 || configuration.fontScale > 1.2f) {
            stackFields(binding.ageGenderRow);
            stackFields(binding.heightWeightRow);
        }
    }

    private void configureNumber(EditText input, int keyboard) {
        input.setKeyListener(TextKeyListener.getInstance());
        input.setRawInputType(keyboard);
    }

    private void stackFields(LinearLayout row) {
        row.setOrientation(LinearLayout.VERTICAL);
        View first = row.getChildAt(0);
        View second = row.getChildAt(1);
        first.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams next = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        next.topMargin = getResources().getDimensionPixelSize(R.dimen.space_12);
        second.setLayoutParams(next);
    }

    private void save() {
        if (!active || !ownsCurrentProfile() || profile.saving()) {
            return;
        }
        Map<String, Object> fields = new LinkedHashMap<>();
        TextInputLayout name = binding.displayNameLayout;
        name.setError(null);
        try {
            fields.put("displayName", ProfileInput.name(binding.displayName.getText()));
        } catch (ProfileInput.Invalid error) {
            name.setError(error.problem == ProfileInput.Problem.REQUIRED
                    ? getString(R.string.profile_name_required)
                    : getString(R.string.profile_name_too_long, ProfileInput.NAME_LIMIT));
        }

        Locale locale = getResources().getConfiguration().getLocales().get(0);
        readNumber(fields, "ageYears", binding.ageLayout, ProfileInput.Measure.AGE, locale);
        readGender(fields);
        readNumber(fields, "heightCm", binding.heightLayout, ProfileInput.Measure.HEIGHT, locale);
        readNumber(fields, "weightKg", binding.weightLayout, ProfileInput.Measure.WEIGHT, locale);
        binding.strideLayout.setError(null);
        try {
            Double stride = StrideInput.parse(binding.stride.getText(), locale);
            if (stride != null) fields.put("strideMeters", stride);
        } catch (IllegalArgumentException error) {
            binding.strideLayout.setError(getString(R.string.stride_invalid));
        }

        String activity = activityLevel();
        binding.activityLevelError.setVisibility(activity == null ? View.VISIBLE : View.GONE);
        for (TextInputLayout field : new TextInputLayout[] { name, binding.ageLayout,
                binding.genderLayout, binding.heightLayout, binding.weightLayout, binding.strideLayout }) {
            if (field.getError() != null) {
                field.getEditText().requestFocus();
                return;
            }
        }
        if (activity == null) {
            binding.activityLow.requestFocus();
            return;
        }
        fields.put("activityLevel", activity);
        WindowInsetsControllerCompat insets = ViewCompat.getWindowInsetsController(binding.getRoot());
        if (insets != null) {
            insets.hide(WindowInsetsCompat.Type.ime());
        }
        if (editMode) {
            for (String key : new String[] {"ageYears", "gender", "heightCm", "weightKg"}) {
                if (!fields.containsKey(key)) {
                    fields.put(key, null); // trường tùy chọn để trống thì xóa giá trị cũ
                }
            }
        }
        profile.save(auth, uid, connected, fields, editMode);
    }

    private void estimateStride() {
        Locale locale = getResources().getConfiguration().getLocales().get(0);
        try {
            Number height = ProfileInput.measurement(binding.height.getText(), ProfileInput.Measure.HEIGHT, locale);
            if (height == null) throw new IllegalArgumentException("Height absent");
            double value = StrideInput.estimateMeters(height.doubleValue());
            DecimalFormat format = new DecimalFormat("0.####", DecimalFormatSymbols.getInstance(locale));
            binding.stride.setText(format.format(value));
            binding.strideLayout.setError(null);
            android.widget.Toast.makeText(this, R.string.stride_estimate_note, android.widget.Toast.LENGTH_LONG).show();
        } catch (ProfileInput.Invalid | IllegalArgumentException error) {
            binding.heightLayout.setError(getString(R.string.stride_height_missing));
        }
    }

    private void readNumber(Map<String, Object> fields, String key, TextInputLayout layout,
                            ProfileInput.Measure measure, Locale locale) {
        layout.setError(null);
        try {
            Number value = ProfileInput.measurement(layout.getEditText().getText(), measure, locale);
            if (value != null) {
                fields.put(key, value);
            }
        } catch (ProfileInput.Invalid error) {
            if (error.problem == ProfileInput.Problem.OUT_OF_RANGE) {
                layout.setError(getString(R.string.profile_number_range, measure.min, measure.max));
            } else if (measure.decimal) {
                char separator = DecimalFormatSymbols.getInstance(locale).getDecimalSeparator();
                layout.setError(getString(R.string.profile_decimal_invalid, separator));
            } else {
                layout.setError(getString(R.string.profile_age_invalid));
            }
        }
    }

    private void readGender(Map<String, Object> fields) {
        binding.genderLayout.setError(null);
        String selected = binding.gender.getText().toString();
        if (selected.equals(getString(R.string.profile_gender_male))) {
            fields.put("gender", "male");
        } else if (selected.equals(getString(R.string.profile_gender_female))) {
            fields.put("gender", "female");
        } else if (selected.equals(getString(R.string.profile_gender_other))) {
            fields.put("gender", "other");
        } else if (!selected.isEmpty() && !selected.equals(getString(R.string.profile_gender_unspecified))) {
            binding.genderLayout.setError(getString(R.string.profile_gender_invalid));
        }
    }

    private String activityLevel() {
        int selected = binding.activityLevel.getCheckedButtonId();
        if (selected == R.id.activity_low) {
            return "low";
        }
        if (selected == R.id.activity_moderate) {
            return "moderate";
        }
        if (selected == R.id.activity_high) {
            return "high";
        }
        return null;
    }

    private void updateConnection(boolean available) {
        if (active && ownsCurrentProfile()) {
            connected = available;
            render(profile.state().getValue());
        }
    }

    private void prefillProfile() {
        UserDatabase.userRoot(auth, uid).child("profile").get().addOnCompleteListener(task -> {
            if (!task.isSuccessful() || !ownsCurrentProfile()) {
                return;
            }
            DataSnapshot saved = task.getResult();
            Locale locale = getResources().getConfiguration().getLocales().get(0);
            binding.displayName.setText(saved.child("displayName").getValue(String.class));
            setNumber(binding.age, saved.child("ageYears").getValue(), locale);
            setNumber(binding.height, saved.child("heightCm").getValue(), locale);
            setNumber(binding.weight, saved.child("weightKg").getValue(), locale);
            Object stride = saved.child("strideMeters").getValue();
            if (stride instanceof Number && Double.isFinite(((Number) stride).doubleValue())
                    && ((Number) stride).doubleValue() > 0) {
                DecimalFormat format = new DecimalFormat("0.################", DecimalFormatSymbols.getInstance(locale));
                binding.strideCurrent.setText(getString(R.string.stride_current, format.format(((Number) stride).doubleValue())));
                binding.strideCurrent.setVisibility(View.VISIBLE);
            }
            String gender = saved.child("gender").getValue(String.class);
            binding.gender.setText("male".equals(gender) ? getString(R.string.profile_gender_male)
                    : "female".equals(gender) ? getString(R.string.profile_gender_female)
                      : "other".equals(gender) ? getString(R.string.profile_gender_other)
                        : getString(R.string.profile_gender_unspecified), false);
            String level = saved.child("activityLevel").getValue(String.class);
            if ("low".equals(level)) {
                binding.activityLevel.check(R.id.activity_low);
            } else if ("moderate".equals(level)) {
                binding.activityLevel.check(R.id.activity_moderate);
            } else if ("high".equals(level)) {
                binding.activityLevel.check(R.id.activity_high);
            }
        });
    }

    private void setNumber(EditText input, Object value, Locale locale) {
        if (value instanceof Number) {
            DecimalFormat format = new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(locale));
            input.setText(format.format(((Number) value).doubleValue()));
        }
    }

    private void render(ProfileViewModel.State state) {
        if (!active || !ownsCurrentProfile()) {
            return;
        }
        if (state == ProfileViewModel.State.SAVED) {
            leaving = true;
            if (!editMode) {
                startActivity(new Intent(this, MainActivity.class));
            }
            finish();
            return;
        }
        boolean saving = state == ProfileViewModel.State.SAVING;
        binding.saveProfile.setEnabled(!saving);
        binding.displayNameLayout.setEnabled(!saving);
        binding.ageLayout.setEnabled(!saving);
        binding.genderLayout.setEnabled(!saving);
        binding.heightLayout.setEnabled(!saving);
        binding.weightLayout.setEnabled(!saving);
        binding.strideLayout.setEnabled(!saving);
        binding.strideEstimateButton.setEnabled(!saving);
        binding.activityLow.setEnabled(!saving);
        binding.activityModerate.setEnabled(!saving);
        binding.activityHigh.setEnabled(!saving);
        binding.profileSaveProgress.setVisibility(saving ? View.VISIBLE : View.GONE);

        int message = 0;
        switch (state) {
            case SAVING:
                message = connected ? R.string.profile_saving : R.string.profile_saving_offline;
                break;
            case OFFLINE:
                message = R.string.profile_save_offline;
                break;
            case DENIED:
                message = R.string.profile_save_denied;
                break;
            case FAILED:
                message = R.string.profile_save_failed;
                break;
            default:
                break;
        }
        if (message != 0) {
            binding.profileSaveStatus.setText(message);
        }
        binding.profileSaveStatus.setVisibility(message == 0 ? View.GONE : View.VISIBLE);
        binding.saveProfile.setText(message != 0 && !saving ? R.string.retry : R.string.profile_save);
        binding.getRoot().setVisibility(View.VISIBLE);
    }

    private void cancelSetup() {
        if (!leaving && !profile.saving()) {
            leaving = true;
            finish();
        }
    }

    private void returnToLogin(boolean signOut) {
        if (leaving) {
            return;
        }
        if (signOut && TrackActivity.hasUnconfirmedResult(TrackingService.lastSnapshot())) {
            new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                    .setMessage(R.string.logout_run_pending)
                    .setPositiveButton(R.string.logout_open_run,
                            (dialog, which) -> startActivity(new Intent(this, TrackActivity.class)))
                    .setNegativeButton(android.R.string.cancel, null).show();
            return;
        }
        leaving = true;
        binding.getRoot().setVisibility(View.INVISIBLE);
        if (signOut && UserDatabase.ownsProfile(auth, uid)) {
            ReminderManager.cancel(this);
            stopService(new Intent(this, TrackingService.class));
            TrackingService.clearFinished();
            TrackActivity.clearSessionState();
            AiChatSession.clear();
            auth.signOut();
            LoginViewModel.clearCredentials(this);
        }
        startActivity(LoginActivity.newTask(this));
        finish();
    }
}
