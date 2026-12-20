package com.example.stepwise;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.view.View;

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
        closeAccountPicker();
        if (facebookCallbacks != null) {
            LoginManager.getInstance().unregisterCallback(facebookCallbacks);
        }
        super.onDestroy();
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
        if (!started || leaving || session.getCurrentUser() == null) {
            return;
        }
        leaving = true;
        closeAccountPicker();
        startActivity(new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
    }

    private void render(LoginViewModel.State state) {
        boolean configured = auth != null && !webClientId.isEmpty();
        boolean busy = login.isBusy() || accountPicker != null;
        busyBack.setEnabled(busy);
        binding.googleSignIn.setEnabled(configured && !busy);
        binding.facebookSignIn.setEnabled(facebookLauncher != null && !busy);
        binding.loginProgress.setVisibility(busy ? View.VISIBLE : View.GONE);
        int message = statusMessage(state, configured);
        binding.loginStatus.setVisibility(message == 0 ? View.GONE : View.VISIBLE);
        if (message != 0) {
            binding.loginStatus.setText(message);
        }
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
                return facebookLauncher == null ? R.string.login_facebook_configuration_missing : 0;
        }
    }
}
