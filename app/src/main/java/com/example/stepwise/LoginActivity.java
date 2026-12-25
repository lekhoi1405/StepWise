package com.example.stepwise;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.widget.EditText;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.GetCredentialCancellationException;
import androidx.credentials.exceptions.GetCredentialException;
import androidx.credentials.exceptions.NoCredentialException;
import androidx.lifecycle.ViewModelProvider;

import com.example.stepwise.databinding.ActivityLoginBinding;
import com.facebook.CallbackManager;
import com.facebook.FacebookCallback;
import com.facebook.FacebookException;
import com.facebook.FacebookSdk;
import com.facebook.login.LoginManager;
import com.facebook.login.LoginResult;
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.auth.FirebaseAuthWeakPasswordException;
import com.google.firebase.auth.FirebaseAuthInvalidUserException;
import com.google.firebase.FirebaseNetworkException;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collection;

public final class LoginActivity extends AppCompatActivity {
    private ActivityLoginBinding binding;
    private FirebaseAuth auth;
    private CredentialManager credentialManager;
    private LoginViewModel login;
    private CallbackManager facebookCallbacks;
    private ActivityResultLauncher<Collection<? extends String>> facebookLauncher;
    private String webClientId = "";
    private CancellationSignal accountPicker;
    private boolean started;
    private boolean leaving;
    private static final int MODE_LOGIN = 0, MODE_REGISTER = 1, MODE_VERIFY = 2;
    private static final long RESEND_INTERVAL = 60_000L;
    private static String lastSentUid;
    private static long lastSentAt;
    private int mode = MODE_LOGIN;
    private boolean emailBusy;
    private boolean gatePending;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable updateResend = new Runnable() {
        @Override public void run() {
            if (binding == null || mode != MODE_VERIFY) return;
            FirebaseUser user = auth == null ? null : auth.getCurrentUser();
            long remaining = user != null && user.getUid().equals(lastSentUid)
                    ? Math.max(0, RESEND_INTERVAL - (SystemClock.elapsedRealtime() - lastSentAt)) : 0;
            binding.authResend.setEnabled(!emailBusy && remaining == 0);
            binding.authResend.setText(remaining == 0 ? getString(R.string.auth_resend)
                    : getString(R.string.auth_resend_wait, (remaining + 999) / 1000));
            if (remaining > 0) handler.postDelayed(this, 1000);
        }
    };

    private final FirebaseAuth.AuthStateListener authStateListener = this::openSignedInScreen;
    private final OnBackPressedCallback busyBack = new OnBackPressedCallback(false) {
        @Override
        public void handleOnBackPressed() {
            if (accountPicker != null) {
                closeAccountPicker();
                login.show(LoginViewModel.State.CANCELED);
            }
        }
    };

    static Intent newTask(Context context) {
        return new Intent(context, LoginActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        binding = ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (view, insets) -> {
            Insets safeArea = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(safeArea.left, safeArea.top, safeArea.right, safeArea.bottom);
            return insets;
        });

        if (!FirebaseApp.getApps(this).isEmpty()) {
            auth = FirebaseAuth.getInstance();
        }
        // Google Services only generates this resource when the JSON includes a Web OAuth client.
        int clientId = getResources().getIdentifier("default_web_client_id", "string", getPackageName());
        if (clientId != 0) {
            webClientId = getString(clientId).trim();
        }

        credentialManager = CredentialManager.create(this);
        login = new ViewModelProvider(this).get(LoginViewModel.class);
        login.observeCredentialClear();
        registerFacebookLogin();
        getOnBackPressedDispatcher().addCallback(this, busyBack);
        binding.googleSignIn.setOnClickListener(view -> chooseGoogleAccount());
        binding.facebookSignIn.setOnClickListener(view -> chooseFacebookAccount());
        binding.authRegister.setOnClickListener(view -> setMode(MODE_REGISTER));
        binding.authBack.setOnClickListener(view -> setMode(MODE_LOGIN));
        binding.authSubmit.setOnClickListener(view -> submitEmail());
        binding.authReset.setOnClickListener(view -> showResetDialog());
        binding.authVerified.setOnClickListener(view -> checkVerified());
        binding.authResend.setOnClickListener(view -> sendVerification(false));
        binding.authSwitchAccount.setOnClickListener(view -> {
            if (emailBusy || auth == null) return;
            auth.signOut();
            setMode(MODE_LOGIN);
        });
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if (emailBusy || gatePending) return;
                if (mode == MODE_REGISTER) setMode(MODE_LOGIN);
                else if (mode == MODE_VERIFY) { if (auth != null) auth.signOut(); setMode(MODE_LOGIN); }
                else { setEnabled(false); getOnBackPressedDispatcher().onBackPressed(); }
            }
        });
        if (savedInstanceState != null) mode = savedInstanceState.getInt("email_auth_mode", MODE_LOGIN);
        setMode(mode);
        login.state().observe(this, this::render);
    }

    @Override
    protected void onStart() {
        super.onStart();
        started = true;
        if (auth != null) {
            auth.addAuthStateListener(authStateListener);
            openSignedInScreen(auth);
        }
    }

    @Override
    protected void onStop() {
        started = false;
        if (auth != null) {
            auth.removeAuthStateListener(authStateListener);
        }
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(updateResend);
        closeAccountPicker();
        if (facebookCallbacks != null) {
            LoginManager.getInstance().unregisterCallback(facebookCallbacks);
        }
        super.onDestroy();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putInt("email_auth_mode", mode);
        super.onSaveInstanceState(state);
    }

    private void registerFacebookLogin() {
        if (auth == null || !FacebookSdk.isInitialized()) {
            return;
        }

        LoginManager manager = LoginManager.getInstance();
        facebookCallbacks = CallbackManager.Factory.create();
        manager.registerCallback(facebookCallbacks, new FacebookCallback<LoginResult>() {
            @Override
            public void onSuccess(LoginResult result) {
                if (login.state().getValue() == LoginViewModel.State.FACEBOOK_CHOOSING) {
                    login.signInWithFacebook(auth, result.getAccessToken().getToken());
                }
            }

            @Override
            public void onCancel() {
                finishFacebookPicker(LoginViewModel.State.FACEBOOK_CANCELED);
            }

            @Override
            public void onError(FacebookException error) {
                finishFacebookPicker(error.getCause() instanceof IOException
                        ? LoginViewModel.State.NETWORK_ERROR : LoginViewModel.State.FACEBOOK_FAILED);
            }
        });
        facebookLauncher = registerForActivityResult(
                manager.createLogInActivityResultContract(facebookCallbacks), result -> {
                    // The SDK's contract already dispatches the result to facebookCallbacks.
                });
    }

    private void chooseFacebookAccount() {
        if (facebookLauncher == null || accountPicker != null || login.isBusy() || leaving) {
            return;
        }
        login.show(LoginViewModel.State.FACEBOOK_CHOOSING);
        try {
            facebookLauncher.launch(Arrays.asList("email", "public_profile"));
        } catch (ActivityNotFoundException | FacebookException error) {
            finishFacebookPicker(LoginViewModel.State.FACEBOOK_FAILED);
        }
    }

    private void finishFacebookPicker(LoginViewModel.State state) {
        if (login.state().getValue() == LoginViewModel.State.FACEBOOK_CHOOSING) {
            login.show(state);
        }
    }

    private void chooseGoogleAccount() {
        if (auth == null || webClientId.isEmpty() || accountPicker != null || login.isBusy()) {
            return;
        }

        GetCredentialRequest request = new GetCredentialRequest.Builder()
                .addCredentialOption(new GetSignInWithGoogleOption.Builder(webClientId).build())
                .build();
        CancellationSignal operation = new CancellationSignal();
        accountPicker = operation;
        login.show(LoginViewModel.State.READY);
        credentialManager.getCredentialAsync(this, request, operation,
                ContextCompat.getMainExecutor(this),
                new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                    @Override
                    public void onResult(GetCredentialResponse result) {
                        if (accountPicker != operation) {
                            return;
                        }
                        accountPicker = null;
                        signInWithGoogleCredential(result);
                    }

                    @Override
                    public void onError(GetCredentialException error) {
                        if (accountPicker != operation) {
                            return;
                        }
                        accountPicker = null;
                        if (error instanceof GetCredentialCancellationException) {
                            login.show(LoginViewModel.State.CANCELED);
                        } else if (error instanceof NoCredentialException) {
                            login.show(LoginViewModel.State.NO_ACCOUNT);
                        } else {
                            login.show(LoginViewModel.State.SIGN_IN_FAILED);
                        }
                    }
                });
    }

    private void signInWithGoogleCredential(GetCredentialResponse result) {
        if (!(result.getCredential() instanceof CustomCredential)) {
            login.show(LoginViewModel.State.SIGN_IN_FAILED);
            return;
        }
        CustomCredential credential = (CustomCredential) result.getCredential();
        if (!GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(credential.getType())) {
            login.show(LoginViewModel.State.SIGN_IN_FAILED);
            return;
        }
        GoogleIdTokenCredential google;
        try {
            google = GoogleIdTokenCredential.createFrom(credential.getData());
        } catch (Exception error) {
            login.show(LoginViewModel.State.SIGN_IN_FAILED);
            return;
        }
        login.signIn(auth, google.getIdToken());
    }

    private void closeAccountPicker() {
        CancellationSignal operation = accountPicker;
        accountPicker = null;
        if (operation != null) {
            operation.cancel();
        }
    }

    private void openSignedInScreen(FirebaseAuth session) {
        if (!started || leaving || emailBusy || gatePending || mode == MODE_VERIFY || session.getCurrentUser() == null) {
            return;
        }
        FirebaseUser user = session.getCurrentUser();
        String uid = user.getUid();
        gatePending = true;
        render(login.state().getValue());
        EmailVerificationGate.check(user, result -> {
            gatePending = false;
            if (!started || leaving || session.getCurrentUser() == null
                    || !uid.equals(session.getCurrentUser().getUid())) return;
            if (result == EmailVerificationGate.Result.UNVERIFIED) {
                setMode(MODE_VERIFY);
                showEmailStatus(R.string.auth_verification_pending);
            } else if (result == EmailVerificationGate.Result.ERROR) {
                render(login.state().getValue());
                showEmailStatus(R.string.auth_verification_error);
            } else {
                leaving = true;
                closeAccountPicker();
                startActivity(new Intent(this, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
                finish();
            }
        });
    }

    private void render(LoginViewModel.State state) {
        boolean configured = auth != null && !webClientId.isEmpty();
        boolean busy = login.isBusy() || accountPicker != null || emailBusy || gatePending;
        busyBack.setEnabled(busy);
        binding.googleSignIn.setEnabled(configured && !busy);
        binding.authEmailLayout.setEnabled(!busy);
        binding.authPasswordLayout.setEnabled(!busy);
        binding.authConfirmLayout.setEnabled(!busy);
        binding.authSubmit.setEnabled(auth != null && !busy);
        binding.authRegister.setEnabled(!busy);
        binding.authReset.setEnabled(auth != null && !busy);
        binding.authVerified.setEnabled(auth != null && !busy);
        binding.authSwitchAccount.setEnabled(!busy);
        binding.authBack.setEnabled(!busy);
        handler.removeCallbacks(updateResend);
        if (mode == MODE_VERIFY) updateResend.run();
        binding.loginProgress.setVisibility(busy ? View.VISIBLE : View.GONE);
        int message = statusMessage(state, configured);
        binding.loginStatus.setVisibility(message == 0 ? View.GONE : View.VISIBLE);
        if (message != 0) {
            binding.loginStatus.setText(message);
        }
    }

    private void setMode(int next) {
        mode = next;
        boolean form = next != MODE_VERIFY;
        binding.authFields.setVisibility(form ? View.VISIBLE : View.GONE);
        binding.authVerifyPanel.setVisibility(form ? View.GONE : View.VISIBLE);
        binding.authBack.setVisibility(next == MODE_REGISTER ? View.VISIBLE : View.GONE);
        binding.authConfirmLayout.setVisibility(next == MODE_REGISTER ? View.VISIBLE : View.GONE);
        binding.authRegister.setVisibility(next == MODE_LOGIN ? View.VISIBLE : View.GONE);
        binding.authReset.setVisibility(next == MODE_LOGIN ? View.VISIBLE : View.GONE);
        binding.googleSignIn.setVisibility(next == MODE_LOGIN ? View.VISIBLE : View.GONE);
        binding.authTitle.setText(next == MODE_REGISTER ? R.string.auth_register
                : next == MODE_VERIFY ? R.string.auth_verify_title : R.string.login_title);
        binding.authSubmit.setText(next == MODE_REGISTER ? R.string.auth_register : R.string.auth_sign_in);
        binding.authPassword.setText("");
        binding.authConfirm.setText("");
        binding.authEmailLayout.setError(null);
        binding.authPasswordLayout.setError(null);
        binding.authConfirmLayout.setError(null);
        binding.loginStatus.setVisibility(View.GONE);
        handler.removeCallbacks(updateResend);
        if (login != null) render(login.state().getValue());
    }

    private static String text(EditText input) {
        return input.getText() == null ? "" : input.getText().toString();
    }

    private void showEmailStatus(int message) {
        if (isFinishing() || isDestroyed()) return;
        binding.loginStatus.setText(message);
        binding.loginStatus.setVisibility(View.VISIBLE);
    }

    private void emailBusy(boolean busy) {
        emailBusy = busy;
        render(login.state().getValue());
        if (busy) showEmailStatus(R.string.auth_working);
    }

    private void submitEmail() {
        if (auth == null || emailBusy || gatePending || login.isBusy() || accountPicker != null) return;
        String email = text(binding.authEmail).trim();
        String password = text(binding.authPassword);
        boolean validEmail = EmailAuthInput.email(email);
        boolean validPassword = EmailAuthInput.password(password, mode == MODE_REGISTER);
        boolean validConfirmation = mode != MODE_REGISTER || EmailAuthInput.matches(password, text(binding.authConfirm));
        binding.authEmailLayout.setError(validEmail ? null : getString(R.string.auth_email_invalid));
        binding.authPasswordLayout.setError(validPassword ? null : getString(password.isEmpty()
                ? R.string.auth_password_required : R.string.auth_password_short));
        binding.authConfirmLayout.setError(validConfirmation ? null : getString(R.string.auth_password_mismatch));
        if (!validEmail || !validPassword || !validConfirmation) return;
        boolean registering = mode == MODE_REGISTER;
        emailBusy(true);
        auth.useAppLanguage();
        com.google.android.gms.tasks.Task<com.google.firebase.auth.AuthResult> task = registering
                ? auth.createUserWithEmailAndPassword(email, password)
                : auth.signInWithEmailAndPassword(email, password);
        task.addOnCompleteListener(result -> {
            if (isFinishing() || isDestroyed()) {
                // Tạo tài khoản đã thành công dù Activity bị tạo lại: vẫn gửi thư một lần.
                if (registering && result.isSuccessful() && result.getResult() != null) {
                    FirebaseUser created = result.getResult().getUser();
                    if (created != null && auth.getCurrentUser() != null
                            && created.getUid().equals(auth.getCurrentUser().getUid())) {
                        created.sendEmailVerification().addOnSuccessListener(ignored -> {
                            lastSentUid = created.getUid();
                            lastSentAt = SystemClock.elapsedRealtime();
                        });
                    }
                }
                return;
            }
            binding.authPassword.setText("");
            binding.authConfirm.setText("");
            if (!result.isSuccessful()) {
                emailBusy(false);
                Exception error = result.getException();
                showEmailStatus(error instanceof FirebaseNetworkException ? R.string.login_network_error
                        : error instanceof FirebaseAuthUserCollisionException ? R.string.auth_email_conflict
                        : error instanceof FirebaseAuthWeakPasswordException ? R.string.auth_password_policy
                        : registering ? R.string.auth_error : R.string.auth_invalid_credentials);
                return;
            }
            if (registering) {
                if (result.getResult() == null || result.getResult().getUser() == null
                        || auth.getCurrentUser() == null || !result.getResult().getUser().getUid()
                        .equals(auth.getCurrentUser().getUid())) {
                    emailBusy(false);
                    showEmailStatus(R.string.auth_error);
                    return;
                }
                setMode(MODE_VERIFY);
                sendVerification(true);
            } else {
                emailBusy(false);
                openSignedInScreen(auth);
            }
        });
    }

    private void sendVerification(boolean registration) {
        FirebaseUser user = auth == null ? null : auth.getCurrentUser();
        if (user == null || (!registration && emailBusy)) return;
        if (!registration && user.getUid().equals(lastSentUid)
                && SystemClock.elapsedRealtime() - lastSentAt < RESEND_INTERVAL) return;
        String uid = user.getUid();
        emailBusy(true);
        user.sendEmailVerification().addOnCompleteListener(task -> {
            if (isFinishing() || isDestroyed() || auth.getCurrentUser() == null
                    || !uid.equals(auth.getCurrentUser().getUid())) return;
            if (task.isSuccessful()) { lastSentUid = uid; lastSentAt = SystemClock.elapsedRealtime(); }
            emailBusy(false);
            showEmailStatus(task.isSuccessful() ? R.string.auth_verification_sent : R.string.auth_verification_error);
        });
    }

    private void checkVerified() {
        FirebaseUser user = auth == null ? null : auth.getCurrentUser();
        if (user == null || emailBusy) return;
        String uid = user.getUid();
        emailBusy(true);
        EmailVerificationGate.check(user, result -> {
            if (isFinishing() || isDestroyed() || auth.getCurrentUser() == null
                    || !uid.equals(auth.getCurrentUser().getUid())) return;
            emailBusy(false);
            if (result == EmailVerificationGate.Result.ALLOWED) {
                leaving = true;
                startActivity(new Intent(this, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
                finish();
            } else showEmailStatus(result == EmailVerificationGate.Result.UNVERIFIED
                    ? R.string.auth_verification_pending : R.string.auth_verification_error);
        });
    }

    private void showResetDialog() {
        if (auth == null || emailBusy) return;
        EditText email = new EditText(this);
        email.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        email.setHint(R.string.auth_email);
        email.setText(text(binding.authEmail).trim());
        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.auth_reset).setMessage(R.string.auth_reset_description)
                .setView(email).setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.auth_send, null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    String address = text(email).trim();
                    if (!EmailAuthInput.email(address)) {
                        email.setError(getString(R.string.auth_email_invalid));
                        return;
                    }
                    dialog.dismiss();
                    emailBusy(true);
                    auth.useAppLanguage();
                    auth.sendPasswordResetEmail(address).addOnCompleteListener(task -> {
                        if (isFinishing() || isDestroyed()) return;
                        emailBusy(false);
                        showEmailStatus(task.isSuccessful() || task.getException() instanceof FirebaseAuthInvalidUserException
                                ? R.string.auth_email_sent : task.getException() instanceof FirebaseNetworkException
                                ? R.string.login_network_error : R.string.auth_error);
                    });
                }));
        dialog.show();
    }

    private int statusMessage(LoginViewModel.State state, boolean configured) {
        if (accountPicker != null) {
            return R.string.login_choosing_account;
        }
        switch (state) {
            case SIGNING_IN:
                return R.string.login_signing_in;
            case CLEARING:
                return R.string.login_clearing_credentials;
            case CANCELED:
                return R.string.login_canceled;
            case NO_ACCOUNT:
                return R.string.login_no_account;
            case NETWORK_ERROR:
                return R.string.login_network_error;
            case SIGN_IN_FAILED:
                return R.string.login_failed;
            case CLEAR_FAILED:
                return R.string.login_clear_failed;
            case FACEBOOK_CHOOSING:
                return R.string.login_facebook_opening;
            case FACEBOOK_CANCELED:
                return R.string.login_facebook_canceled;
            case FACEBOOK_FAILED:
                return R.string.login_facebook_failed;
            case ACCOUNT_CONFLICT:
                return R.string.login_account_conflict;
            default:
                if (!configured) {
                    return R.string.login_configuration_missing;
                }
                return 0;
        }
    }
}
