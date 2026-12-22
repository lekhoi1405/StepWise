package com.example.stepwise;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DatabaseError;

import java.util.Map;

public final class ProfileViewModel extends ViewModel {
    enum State { READY, OFFLINE, SAVING, SAVED, DENIED, FAILED }

    private final MutableLiveData<State> state = new MutableLiveData<>(State.READY);

    LiveData<State> state() {
        return state;
    }

    boolean saving() {
        return state.getValue() == State.SAVING;
    }

    void save(FirebaseAuth auth, String uid, boolean connected, Map<String, Object> fields,
              boolean edit) {
        if (saving() || state.getValue() == State.SAVED || !UserDatabase.ownsProfile(auth, uid)) {
            return;
        }
        if (!connected) {
            state.setValue(State.OFFLINE);
            return;
        }
        state.setValue(State.SAVING);
        (edit ? UserDatabase.updateProfile(auth, uid, fields)
                : UserDatabase.createProfile(auth, uid, fields)).addOnCompleteListener(task -> {
            if (!UserDatabase.ownsProfile(auth, uid)) {
                return;
            }
            if (task.isSuccessful()) {
                Object weight = fields.get("weightKg");
                if (weight instanceof Number) {
                    String today = java.time.LocalDate.now(GoalHistory.ZONE).toString();
                    UserDatabase.userRoot(auth, uid)
                            .child("weightHistory").child(today).setValue(weight);
                }
                state.setValue(State.SAVED);
            } else if (task.getException() instanceof UserDatabase.DatabaseFailure) {
                int code = ((UserDatabase.DatabaseFailure) task.getException()).code;
                if (code == DatabaseError.PERMISSION_DENIED) {
                    state.setValue(State.DENIED);
                } else if (code == DatabaseError.DISCONNECTED || code == DatabaseError.NETWORK_ERROR) {
                    state.setValue(State.OFFLINE);
                } else {
                    state.setValue(State.FAILED);
                }
            } else {
                state.setValue(State.FAILED);
            }
        });
    }
}
