package com.example.stepwise;

import android.Manifest;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.content.pm.PackageManager;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.stepwise.databinding.ActivityMainBinding;
import com.example.stepwise.databinding.ViewStepwiseStatusBinding;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DatabaseError;

import java.util.Locale;

public class MainActivity extends AppCompatActivity {
    private static final long PROFILE_TIMEOUT_MILLIS = 10_000;

    private ActivityMainBinding binding;
    private FirebaseAuth auth;
    private String viewedUid;
    private int profileRequest;
    private boolean started;
    private boolean leaving;
    private String verificationPendingUid;
    private int verificationRequest;
    private StepTracker stepTracker;
    private ReviewController reviewController;
    private DashboardController dashboardController;
    private final ActivityResultLauncher<String> activityRecognitionPermission =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    startSteps(viewedUid);
                } else if (stepTracker != null) {
                    stepTracker.denied();
                }
            });

    private final Handler mainThread = new Handler(Looper.getMainLooper());
    private final Runnable profileTimeout = () -> {
        if (isViewing(viewedUid)) {
            profileRequest++;
            showProfileStatus(R.string.profile_check_timeout, false, true);
        }
    };
    private final FirebaseAuth.AuthStateListener authStateListener = this::showSession;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);

        binding = ActivityMainBinding.inflate(getLayoutInflater());
        binding.getRoot().setVisibility(View.INVISIBLE);
        setContentView(binding.getRoot());
        MainNavigation.setup(this, findViewById(R.id.bottom_navigation), R.id.nav_home, false, null);
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (view, insets) -> {
            Insets safeArea = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(safeArea.left, safeArea.top, safeArea.right, safeArea.bottom);
            return insets;
        });

        if (!FirebaseApp.getApps(this).isEmpty()) {
            auth = FirebaseAuth.getInstance();
        }
        stepTracker = new StepTracker(this, binding.stepsPanel,
                () -> activityRecognitionPermission.launch(Manifest.permission.ACTIVITY_RECOGNITION));
        reviewController = new ReviewController(binding.reviewPanel);
        dashboardController = new DashboardController(this, binding.dashboardPanel);
        String version = "1.0";
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException ignored) {
            // giữ phiên bản mặc định
        }
        binding.aboutText.setText(getString(R.string.about_text, version));
        binding.startRun.setOnClickListener(view -> startActivity(new Intent(this, TrackActivity.class)));
        binding.openGoals.setOnClickListener(view -> startActivity(new Intent(this, GoalActivity.class)));
        binding.openHistory.setOnClickListener(view -> startActivity(new Intent(this, HistoryActivity.class)));
        binding.openAiChat.setOnClickListener(view -> startActivity(new Intent(this, AiChatActivity.class)));
        binding.statusPanel.retryProfile.setOnClickListener(view -> loadProfile());
        binding.signOut.setOnClickListener(view -> returnToLogin(true));
        binding.openProfile.setOnClickListener(view -> {
            if (viewedUid != null) {
                startActivity(ProfileActivity.editIntent(this, viewedUid));
            }
        });
        binding.openSettings.setOnClickListener(view ->
                startActivity(new Intent(this, SettingsActivity.class)));
        binding.openWeather.setOnClickListener(view ->
                startActivity(new Intent(this, WeatherActivity.class)));
    }

    @Override
    protected void onStart() {
        super.onStart();
        started = true;
        if (auth == null) {
            returnToLogin(false);
            return;
        }
        auth.addAuthStateListener(authStateListener);
        showSession(auth);
    }

    @Override
    protected void onStop() {
        started = false;
        verificationRequest++;
        verificationPendingUid = null;
        stopViewingSession();
        if (auth != null) {
            auth.removeAuthStateListener(authStateListener);
        }
        super.onStop();
    }

    private void showSession(FirebaseAuth session) {
        AiChatSession.bind(session);
        if (!started || leaving) {
            return;
        }
        FirebaseUser user = session.getCurrentUser();
        ReminderManager.cancelIfDifferent(this, user == null ? null : user.getUid());
        if (user == null) {
            returnToLogin(false);
        } else if (!user.getUid().equals(viewedUid) && !user.getUid().equals(verificationPendingUid)) {
            String candidate = user.getUid();
            verificationPendingUid = candidate;
            int request = ++verificationRequest;
            EmailVerificationGate.check(user, result -> {
                if (!started || leaving || request != verificationRequest || auth.getCurrentUser() == null
                        || !candidate.equals(auth.getCurrentUser().getUid())) return;
                verificationPendingUid = null;
                if (result != EmailVerificationGate.Result.ALLOWED) {
                    returnToLogin(false);
                    return;
                }
                viewedUid = candidate;
                loadProfile();
            });
        }
    }

    private void loadProfile() {
        String uid = viewedUid;
        if (!isViewing(uid)) {
            return;
        }
        mainThread.removeCallbacks(profileTimeout);
        int request = ++profileRequest;
        if (!UserDatabase.isConfigured()) {
            showProfileStatus(R.string.profile_database_missing, false, false);
            return;
        }
        showProfileStatus(R.string.profile_loading, true, false);
        // A database read can stay pending while the SDK waits to reconnect.
        mainThread.postDelayed(profileTimeout, PROFILE_TIMEOUT_MILLIS);
        UserDatabase.hasCurrentProfile(auth).addOnCompleteListener(this, task -> {
            if (request != profileRequest || !isViewing(uid)) {
                return;
            }
            mainThread.removeCallbacks(profileTimeout);
            if (!task.isSuccessful()) {
                showProfileStatus(profileReadError(task.getException()), false, true);
            } else if (Boolean.TRUE.equals(task.getResult())) {
                showProfileStatus(0, false, false);
                startSteps(uid);
            } else {
                leaving = true;
                stopViewingSession();
                startActivity(ProfileActivity.newIntent(this, uid));
                finish();
            }
        });
    }

    private void startSteps(String uid) {
        if (stepTracker != null && isViewing(uid)) {
            stepTracker.start(auth, uid);
            binding.startRun.setVisibility(View.GONE);


            binding.openAiChat.setVisibility(View.VISIBLE);
            findViewById(R.id.nav_container).setVisibility(View.VISIBLE);
            reviewController.start(auth, uid);
            dashboardController.start(auth, uid);
        }
    }

    private int profileReadError(Exception error) {
        if (error instanceof UserDatabase.DatabaseFailure
                && ((UserDatabase.DatabaseFailure) error).code == DatabaseError.DISCONNECTED) {
            return R.string.profile_check_offline;
        }
        // DatabaseReference.get() reports backend errors as an exception message.
        String message = error == null || error.getMessage() == null
                ? "" : error.getMessage().toLowerCase(Locale.ROOT);
        if (message.contains("permission denied") || message.contains("permission_denied")) {
            return R.string.profile_check_denied;
        }
        if (message.contains("offline") || message.contains("disconnected")) {
            return R.string.profile_check_offline;
        }
        return R.string.profile_load_failed;
    }

    private boolean isViewing(String uid) {
        FirebaseUser current = auth == null ? null : auth.getCurrentUser();
        return !leaving && uid != null && uid.equals(viewedUid)
                && current != null && uid.equals(current.getUid());
    }

    private void showProfileStatus(int message, boolean loading, boolean canRetry) {
        ViewStepwiseStatusBinding panel = binding.statusPanel;
        int title = R.string.profile_load_title;
        int icon = R.drawable.ic_stepwise_warning;
        int body = message;

        if (message == 0) {
            title = R.string.startup_empty_state;
            icon = R.drawable.ic_stepwise_activity;
            body = R.string.startup_subtitle;
        } else if (loading) {
            title = R.string.profile_loading;
            body = 0;
        }

        panel.statusTitle.setText(title);
        panel.statusIcon.setImageResource(icon);
        panel.statusIcon.setVisibility(loading ? View.GONE : View.VISIBLE);
        panel.profileStatus.setVisibility(body == 0 ? View.GONE : View.VISIBLE);
        if (body != 0) {
            panel.profileStatus.setText(body);
        }
        panel.profileProgress.setVisibility(loading ? View.VISIBLE : View.GONE);
        panel.retryProfile.setVisibility(canRetry ? View.VISIBLE : View.GONE);
        panel.getRoot().setVisibility(message == 0 ? View.GONE : View.VISIBLE);
        binding.getRoot().setVisibility(View.VISIBLE);
    }

    private void stopViewingSession() {
        if (reviewController != null) {
            reviewController.stop();
            if (dashboardController != null) {
                dashboardController.stop();
            }
        }
        binding.startRun.setVisibility(View.GONE);
        binding.openGoals.setVisibility(View.GONE);
        binding.openHistory.setVisibility(View.GONE);
        binding.openAiChat.setVisibility(View.GONE);
        findViewById(R.id.nav_container).setVisibility(View.GONE);
        if (stepTracker != null) {
            stepTracker.stop();
        }
        mainThread.removeCallbacks(profileTimeout);
        profileRequest++;
        viewedUid = null;
        binding.statusPanel.profileStatus.setText(null);
        binding.getRoot().setVisibility(View.INVISIBLE);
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
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
            return;
        }
        leaving = true;
        stopViewingSession();
        if (auth != null) {
            auth.removeAuthStateListener(authStateListener);
            if (signOut) {
                ReminderManager.cancel(this);
                stopService(new Intent(this, TrackingService.class));
                TrackingService.clearFinished();
                TrackActivity.clearSessionState();
                AiChatSession.clear();
                auth.signOut();
                LoginViewModel.clearCredentials(this);
            }
        }
        startActivity(LoginActivity.newTask(this));
        finish();
    }
}
