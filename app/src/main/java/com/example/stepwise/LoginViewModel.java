package com.example.stepwise;

import android.content.Context;

import androidx.core.content.ContextCompat;
import androidx.credentials.ClearCredentialStateRequest;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.exceptions.ClearCredentialException;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.facebook.FacebookSdk;
import com.facebook.login.LoginManager;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.TaskCompletionSource;
import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FacebookAuthProvider;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.auth.GoogleAuthProvider;

public final class LoginViewModel extends ViewModel {
    enum State {
        READY, SIGNING_IN, CLEARING, CANCELED, NO_ACCOUNT, NETWORK_ERROR, SIGN_IN_FAILED,
        CLEAR_FAILED, FACEBOOK_CHOOSING, FACEBOOK_CANCELED, FACEBOOK_FAILED, ACCOUNT_CONFLICT
    }

    private static Task<Boolean> pendingCredentialClear;
    private final MutableLiveData<State> state = new MutableLiveData<>(State.READY);

    LiveData<State> state() {
        return state;
    }

    void show(State next) {
        state.setValue(next);
    }

    boolean isBusy() {
        State current = state.getValue();
        return current == State.SIGNING_IN || current == State.CLEARING
                || current == State.FACEBOOK_CHOOSING;
    }

    void signIn(FirebaseAuth auth, String idToken) {
        signInWithCredential(auth, GoogleAuthProvider.getCredential(idToken, null));
    }

    void signInWithFacebook(FirebaseAuth auth, String accessToken) {
        signInWithCredential(auth, FacebookAuthProvider.getCredential(accessToken));
    }

    private void signInWithCredential(FirebaseAuth auth, AuthCredential credential) {
        boolean facebook = FacebookAuthProvider.PROVIDER_ID.equals(credential.getProvider());
        show(State.SIGNING_IN);
        auth.signInWithCredential(credential).addOnFailureListener(error -> {
            if (facebook) {
                clearFacebookSession();
            }
            if (error instanceof FirebaseAuthUserCollisionException) {
                show(State.ACCOUNT_CONFLICT);
            } else if (error instanceof FirebaseNetworkException) {
                show(State.NETWORK_ERROR);
            } else {
                show(facebook ? State.FACEBOOK_FAILED : State.SIGN_IN_FAILED);
            }
        });
        // On success, the current Activity routes from the Firebase auth state.
    }

    private static void clearFacebookSession() {
        if (FacebookSdk.isInitialized()) {
            LoginManager.getInstance().logOut();
        }
    }

    static void clearCredentials(Context context) {
        clearFacebookSession();
        Context app = context.getApplicationContext();
        TaskCompletionSource<Boolean> completion = new TaskCompletionSource<>();
        pendingCredentialClear = completion.getTask();
        CredentialManager.create(app).clearCredentialStateAsync(new ClearCredentialStateRequest(),
                null, ContextCompat.getMainExecutor(app),
                new CredentialManagerCallback<Void, ClearCredentialException>() {
                    @Override
                    public void onResult(Void result) {
                        completion.setResult(true);
                    }

                    @Override
                    public void onError(ClearCredentialException error) {
                        completion.setResult(false);
                    }
                });
    }

    void observeCredentialClear() {
        if (pendingCredentialClear == null) {
            return;
        }
        Task<Boolean> task = pendingCredentialClear;
        pendingCredentialClear = null;
        show(State.CLEARING);
        task.addOnSuccessListener(cleared -> show(cleared ? State.READY : State.CLEAR_FAILED));
    }
}
