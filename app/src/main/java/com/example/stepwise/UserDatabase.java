package com.example.stepwise;

import androidx.annotation.NonNull;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.TaskCompletionSource;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.MutableData;
import com.google.firebase.database.Transaction;
import com.google.firebase.database.ValueEventListener;

import java.util.HashMap;
import java.util.Map;

final class UserDatabase {
    private static FirebaseDatabase database;

    private UserDatabase() {
    }

    static boolean isConfigured() {
        String url = FirebaseApp.getInstance().getOptions().getDatabaseUrl();
        return url != null && !url.isEmpty();
    }

    private static synchronized FirebaseDatabase database() {
        if (database == null || database.getApp() != FirebaseApp.getInstance()) {
            FirebaseDatabase instance = FirebaseDatabase.getInstance();
            // Persistence must be configured before creating any reference.
            instance.setPersistenceEnabled(true);
            database = instance;
        }
        return database;
    }

    static Task<Boolean> hasCurrentProfile(FirebaseAuth auth) {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            return Tasks.forException(new IllegalStateException("No active session"));
        }
        FirebaseDatabase instance = database();
        return profile(instance, user.getUid()).get()
                .onSuccessTask(profile -> profile.exists()
                        ? Tasks.forResult(true) : confirmConnection(instance));
    }

    static boolean ownsProfile(FirebaseAuth auth, String uid) {
        FirebaseUser user = auth == null ? null : auth.getCurrentUser();
        return user != null && user.getUid().equals(uid);
    }

    static DatabaseReference connectionStatus() {
        return database().getReference(".info/connected");
    }

    static DatabaseReference userRoot(FirebaseAuth auth, String uid) {
        if (!ownsProfile(auth, uid)) {
            throw new IllegalStateException("No active session");
        }
        return database().getReference("users").child(uid);
    }

    static DatabaseReference serverTimeOffset() {
        return database().getReference(".info/serverTimeOffset");
    }

    static Task<Void> createProfile(FirebaseAuth auth, String uid, Map<String, Object> fields) {
        if (!ownsProfile(auth, uid)) {
            return Tasks.forException(new IllegalStateException("No active session"));
        }
        TaskCompletionSource<Void> result = new TaskCompletionSource<>();
        profile(database(), uid).runTransaction(new Transaction.Handler() {
            @NonNull
            @Override
            public Transaction.Result doTransaction(@NonNull MutableData current) {
                if (!ownsProfile(auth, uid) || current.getValue() != null) {
                    return Transaction.abort();
                }
                current.setValue(fields);
                return Transaction.success(current);
            }

            @Override
            public void onComplete(DatabaseError error, boolean committed, DataSnapshot snapshot) {
                if (error != null) {
                    result.setException(new DatabaseFailure(error.getCode()));
                } else if (committed || (snapshot != null && snapshot.exists())) {
                    result.setResult(null);
                } else {
                    result.setException(new IllegalStateException("Profile creation aborted"));
                }
            }
        }, false);
        return result.getTask();
    }

    static Task<Void> updateProfile(FirebaseAuth auth, String uid, Map<String, Object> fields) {
        if (!ownsProfile(auth, uid)) {
            return Tasks.forException(new IllegalStateException("No active session"));
        }
        TaskCompletionSource<Void> result = new TaskCompletionSource<>();
        profile(database(), uid).updateChildren(fields, (error, reference) -> {
            if (error != null) {
                result.setException(new DatabaseFailure(error.getCode()));
            } else {
                result.setResult(null);
            }
        });
        return result.getTask();
    }

    /** Xóa các nhánh dữ liệu của chính người dùng bằng một thao tác duy nhất. */
    static Task<Void> deleteBranches(FirebaseAuth auth, String uid, java.util.List<String> branches) {
        if (!ownsProfile(auth, uid)) {
            return Tasks.forException(new IllegalStateException("No active session"));
        }
        Map<String, Object> updates = new HashMap<>();
        for (String branch : branches) {
            if ("runs".equals(branch) || "steps".equals(branch) || "goals".equals(branch)
                    || "reviews".equals(branch) || "profile".equals(branch)) {
                updates.put(branch, null);
            }
        }
        if (branches.contains("profile")) updates.put("weightHistory", null);
        if (updates.isEmpty()) {
            return Tasks.forException(new IllegalArgumentException("Nothing to delete"));
        }
        return database().getReference("users").child(uid).updateChildren(updates);
    }

    /** Ghi đơn vị hiển thị vào hồ sơ, chỉ khi hồ sơ đã tồn tại (không tạo hồ sơ rỗng). */
    static void setDisplayUnit(FirebaseAuth auth, String uid, String unit) {
        if (!ownsProfile(auth, uid)) {
            return;
        }
        profile(database(), uid).runTransaction(new Transaction.Handler() {
            @NonNull
            @Override
            public Transaction.Result doTransaction(@NonNull MutableData current) {
                if (current.getValue() == null) {
                    return Transaction.abort();
                }
                current.child("displayUnit").setValue(unit);
                return Transaction.success(current);
            }

            @Override
            public void onComplete(DatabaseError error, boolean committed, DataSnapshot snapshot) {
                // Lựa chọn đã lưu ở máy, lỗi ghi lên hồ sơ không làm mất lựa chọn
            }
        }, false);
    }

    static Task<DataSnapshot> readSteps(FirebaseAuth auth, String uid, String day) {
        if (!ownsProfile(auth, uid)) {
            return Tasks.forException(new IllegalStateException("No active session"));
        }
        return steps(database(), uid, day).get();
    }

    /** Chỉ ghi hai trường của bước, giữ nguyên các trường khác của ngày. */
    static Task<Void> writeSteps(FirebaseAuth auth, String uid, String day,
                                 long stepCount, long sensorBaseline) {
        if (!ownsProfile(auth, uid)) {
            return Tasks.forException(new IllegalStateException("No active session"));
        }
        Map<String, Object> fields = new HashMap<>();
        fields.put("stepCount", stepCount);
        fields.put("sensorBaseline", sensorBaseline);
        return steps(database(), uid, day).updateChildren(fields);
    }

    static Task<Void> writeRun(FirebaseAuth auth, String uid, String runId,
                               Map<String, Object> fields) {
        if (!ownsProfile(auth, uid)) {
            return Tasks.forException(new IllegalStateException("No active session"));
        }
        return database().getReference("users").child(uid).child("runs").child(runId).setValue(fields);
    }

    private static DatabaseReference steps(FirebaseDatabase instance, String uid, String day) {
        return instance.getReference("users").child(uid).child("steps").child(day);
    }

    private static DatabaseReference profile(FirebaseDatabase instance, String uid) {
        return instance.getReference("users").child(uid).child("profile");
    }

    static final class DatabaseFailure extends Exception {
        final int code;

        DatabaseFailure(int code) {
            this.code = code;
        }
    }

    private static Task<Boolean> confirmConnection(FirebaseDatabase instance) {
        // A cached empty snapshot while offline cannot confirm that setup is needed.
        TaskCompletionSource<Boolean> result = new TaskCompletionSource<>();
        instance.getReference(".info/connected")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (Boolean.TRUE.equals(snapshot.getValue(Boolean.class))) {
                            result.setResult(false);
                        } else {
                            result.setException(new DatabaseFailure(DatabaseError.DISCONNECTED));
                        }
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        result.setException(error.toException());
                    }
                });
        return result.getTask();
    }
}
