package com.example.stepwise;

import android.view.View;
import android.util.Log;
import android.widget.Toast;
import androidx.core.content.ContextCompat;
import com.example.stepwise.databinding.ViewStepwiseReviewBinding;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.common.util.concurrent.FutureCallback;
import com.google.common.util.concurrent.Futures;
import com.google.firebase.ai.FirebaseAI;
import com.google.firebase.ai.type.GenerativeBackend;
import com.google.firebase.ai.GenerativeModel;
import com.google.firebase.ai.java.GenerativeModelFutures;
import com.google.firebase.ai.type.Content;
import com.google.firebase.ai.type.GenerateContentResponse;
import com.google.firebase.ai.type.GenerationConfig;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.appcheck.FirebaseAppCheck;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.MutableData;
import com.google.firebase.database.Transaction;
import com.google.firebase.database.ValueEventListener;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import org.json.JSONObject;

/** Nhận xét AI tách biệt nhận xét theo luật. Mỗi lần gửi đều hỏi đồng ý. */
final class AiReviewController {
    private static void diagnostic(String stage, Throwable error) {
        String type = error == null ? "unknown" : error.getClass().getSimpleName();
        String category = "";
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            String msg = cause.getMessage();
            if (msg == null) continue;
            String lower = msg.toLowerCase(java.util.Locale.ROOT);
            if (lower.contains("404") || lower.contains("not found")) category += " not_found";
            if (lower.contains("403") || lower.contains("permission_denied")) category += " permission";
            if (lower.contains("429") || lower.contains("resource_exhausted") || lower.contains("quota")) category += " quota";
            if (lower.contains("400") || lower.contains("invalid_argument")) category += " invalid_argument";
            if (lower.contains("401") || lower.contains("unauthenticated")) category += " unauthenticated";
            if (lower.contains("api key")) category += " api_key";
            if (lower.contains("app check") || lower.contains("appcheck")) category += " app_check";
            if (lower.contains("api has not been used") || lower.contains("api is not enabled")) category += " api_disabled";
            if (lower.contains("billing")) category += " billing";
            if (lower.contains("503") || lower.contains("unavailable")) category += " unavailable";
            if (lower.contains("500") || lower.contains("internal")) category += " internal";
            if (lower.contains("502") || lower.contains("bad gateway")) category += " bad_gateway";
            if (lower.contains("504") || lower.contains("timeout")) category += " timeout";
            if (lower.contains("model")) category += " model";
            if (lower.contains("region") || lower.contains("location") || lower.contains("country")) category += " region";
            if (lower.contains("not supported") || lower.contains("unsupported")) category += " unsupported";
            if (lower.contains("expired") || lower.contains("deprecat")) category += " expired";
            if (lower.contains("overload") || lower.contains("capacity")) category += " overload";
            if (lower.contains("network") || lower.contains("connect")) category += " connection";
            if (lower.contains("safety") || lower.contains("blocked")) category += " blocked";
            if (lower.contains("project")) category += " project";
            if (lower.contains("disabled")) category += " disabled";
            if (lower.contains("invalid")) category += " invalid";
            if (lower.contains("json") || lower.contains("parse")) category += " json";
            if (lower.contains("authentication") || lower.contains("credential")) category += " authentication";
        }
        Log.w("StepWiseAI", stage + ": " + type + category);
    }
    private final ViewStepwiseReviewBinding views;
    private final FirebaseAuth auth;
    private final String uid;
    private volatile boolean active;
    private boolean pending;
    private Object savedValue;
    private String savedHash;
    private boolean hasReview;
    private Long observedSteps;
    private ValueEventListener stepsListener;
    private DatabaseReference stepsReference;
    private final LocalDate day = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));

    AiReviewController(ViewStepwiseReviewBinding views, FirebaseAuth auth, String uid) {
        this.views = views;
        this.auth = auth;
        this.uid = uid;
    }

    private boolean current() {
        return active && UserDatabase.ownsProfile(auth, uid)
                && day.equals(LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")));
    }

    void start() {
        active = true;
        views.reviewAiText.setText("");
        views.reviewAiStatus.setText("");
        views.reviewAiButton.setEnabled(true);
        views.reviewAiButton.setOnClickListener(v -> {
            if (!current() || pending) return;
            loadData();
        });
        stepsReference = UserDatabase.userRoot(auth, uid).child("steps")
                .child(day.minusDays(1).toString()).child("stepCount");
        stepsListener = new ValueEventListener() {
            @Override public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!current()) return;
                Object value = snapshot.getValue();
                observedSteps = AiReviewValidation.validSteps(value) ? ((Number) value).longValue() : null;
                updateButton();
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {
                if (!current()) return;
                observedSteps = null;
                updateButton();
            }
        };
        stepsReference.addValueEventListener(stepsListener);
        reference().get().addOnCompleteListener(task -> {
            if (!current() || pending || !task.isSuccessful()) return;
            applySaved(task.getResult());
        });
    }

    void stop() {
        active = false;
        if (stepsReference != null && stepsListener != null) stepsReference.removeEventListener(stepsListener);
        views.reviewAiText.setText("");
        views.reviewAiStatus.setText("");
        views.reviewAiButton.setOnClickListener(null);
    }

    private void applySaved(DataSnapshot saved) {
        savedValue = saved.getValue();
        String source = saved.child("source").getValue(String.class);
        String text = saved.child("text").getValue(String.class);
        hasReview = "ai".equals(source) && text != null && !text.isEmpty();
        savedHash = hasReview ? saved.child("inputHash").getValue(String.class) : null;
        if (hasReview) show(text);
        updateButton();
    }

    private void updateButton() {
        boolean changed = hasReview && observedSteps != null
                && !AiReviewInput.unchanged(true, savedHash, AiReviewInput.hash(day, observedSteps));
        views.reviewAiButton.setText(changed ? R.string.review_ai_update : R.string.review_ai_button);
    }

    private DatabaseReference reference() {
        return UserDatabase.userRoot(auth, uid).child("reviews").child("ai_day_" + day);
    }

    private void loadData() {
        if (!current()) return;
        pending = true;
        views.reviewAiButton.setEnabled(false);
        views.reviewAiStatus.setText(R.string.review_ai_loading);
        reference().get().addOnCompleteListener(reviewTask -> {
            if (!current()) return;
            if (!reviewTask.isSuccessful()) {
                finish(R.string.review_ai_error);
                return;
            }
            applySaved(reviewTask.getResult());
            if (savedValue != null && !hasReview) {
                finish(R.string.review_ai_changed_during);
                return;
            }
            stepsReference.get().addOnCompleteListener(task -> {
                if (!current()) return;
                Object value = task.isSuccessful() ? task.getResult().getValue() : null;
                if (!AiReviewValidation.validSteps(value)) {
                    diagnostic(task.isSuccessful() ? "steps_invalid" : "steps_read", task.getException());
                    finish(task.isSuccessful() ? R.string.review_ai_missing : R.string.review_ai_error);
                    return;
                }
                long steps = ((Number) value).longValue();
                observedSteps = steps;
                updateButton();
                String inputHash = AiReviewInput.hash(day, steps);
                if (AiReviewInput.unchanged(hasReview, savedHash, inputHash)) {
                    pending = false;
                    views.reviewAiButton.setEnabled(true);
                    views.reviewAiStatus.setText("");
                    Toast.makeText(views.getRoot().getContext(), R.string.review_ai_unchanged, Toast.LENGTH_SHORT).show();
                    return;
                }
                Object expected = savedValue;
                new MaterialAlertDialogBuilder(views.getRoot().getContext())
                        .setMessage(R.string.review_ai_consent)
                        .setNegativeButton(android.R.string.cancel, (dialog, which) -> cancelPending())
                        .setOnCancelListener(dialog -> cancelPending())
                        .setPositiveButton(R.string.review_ai_accept, (dialog, which) -> confirmSend(steps, expected))
                        .show();
            });
        });
    }

    private void cancelPending() {
        if (!current()) return;
        pending = false;
        views.reviewAiButton.setEnabled(true);
        views.reviewAiStatus.setText("");
    }

    private void confirmSend(long steps, Object expected) {
        if (!current()) return;
        stepsReference.get().addOnCompleteListener(task -> {
            if (!current()) return;
            Object latest = task.isSuccessful() ? task.getResult().getValue() : null;
            if (!AiReviewValidation.validSteps(latest)
                    || ((Number) latest).longValue() != steps) {
                finish(task.isSuccessful() ? R.string.review_ai_changed_during : R.string.review_ai_error);
                return;
            }
            send(steps, expected);
        });
    }

    private void send(long steps, Object expected) {
        if (!current()) return;
        StepWiseAppCheck.install();
        FirebaseAppCheck.getInstance().getAppCheckToken(false).addOnCompleteListener(task -> {
            if (!current()) return;
            if (!task.isSuccessful() || task.getResult() == null
                    || task.getResult().getToken().isEmpty()) {
                diagnostic("app_check", task.getException());
                finish(R.string.review_ai_error);
                return;
            }
            sendVerified(steps, expected);
        });
    }

    private void sendVerified(long steps, Object expected) {
        String prompt = "Trả về JSON duy nhất với khóa text là chuỗi tiếng Việt không quá 400 ký tự. "
                + "Nhận xét tích cực ngắn về số bước đã quan sát hôm qua, có thể thiếu cả ngày. "
                + "Chưa có căn cứ về dữ liệu đầy đủ bảy ngày và mục tiêu, không suy đoán hay so sánh các số liệu đó. "
                + "Không nêu con số, không chẩn đoán, không tư vấn y tế, không đề xuất mục tiêu. "
                + "Dữ liệu: số bước quan sát=" + steps;
        try {
            GenerationConfig config = new GenerationConfig.Builder()
                    .setResponseMimeType("application/json")
                    .build();
            GenerativeModel model = FirebaseAI.getInstance(GenerativeBackend.googleAI())
                    .generativeModel("gemini-3.5-flash-lite", config);
            Content content = new Content.Builder().addText(prompt).build();
            Futures.addCallback(GenerativeModelFutures.from(model).generateContent(content),
                    new FutureCallback<GenerateContentResponse>() {
                        @Override public void onSuccess(GenerateContentResponse result) {
                            if (!current()) return;
                            try {
                                String text = new JSONObject(result.getText()).getString("text").trim();
                                if (!AiReviewValidation.validText(text)) {
                                    diagnostic("response_invalid", null);
                                    finish(R.string.review_ai_error);
                                    return;
                                }
                                save(text, steps, expected);
                            } catch (Exception e) {
                                diagnostic("response_parse", e);
                                finish(R.string.review_ai_error);
                            }
                        }
                        @Override public void onFailure(Throwable error) {
                            diagnostic("gemini_request", error);
                            if (current()) finish(R.string.review_ai_error);
                        }
                    }, ContextCompat.getMainExecutor(views.getRoot().getContext()));
        } catch (Exception e) {
            diagnostic("gemini_setup", e);
            finish(R.string.review_ai_error);
        }
    }

    private void save(String text, long steps, Object expected) {
        if (!current()) return;
        stepsReference.get().addOnCompleteListener(task -> {
            if (!current()) return;
            Object latest = task.isSuccessful() ? task.getResult().getValue() : null;
            if (!AiReviewValidation.validSteps(latest)
                    || ((Number) latest).longValue() != steps) {
                finish(task.isSuccessful() ? R.string.review_ai_changed_during : R.string.review_ai_error);
                return;
            }
            writeReview(text, steps, expected);
        });
    }

    private void writeReview(String text, long steps, Object expected) {
        if (!current()) return;
        Map<String, Object> data = new HashMap<>();
        data.put("text", text);
        data.put("source", "ai");
        data.put("createdAt", System.currentTimeMillis());
        data.put("inputHash", AiReviewInput.hash(day, steps));
        reference().runTransaction(new Transaction.Handler() {
            @NonNull @Override public Transaction.Result doTransaction(@NonNull MutableData node) {
                if (!current() || !Objects.equals(node.getValue(), expected)) return Transaction.abort();
                node.setValue(data);
                return Transaction.success(node);
            }

            @Override public void onComplete(@Nullable DatabaseError error, boolean committed,
                                             @Nullable DataSnapshot snapshot) {
                if (!current()) return;
                pending = false;
                views.reviewAiButton.setEnabled(true);
                if (error == null && committed) {
                    savedValue = data;
                    savedHash = (String) data.get("inputHash");
                    hasReview = true;
                    show(text);
                    views.reviewAiStatus.setText("");
                    updateButton();
                } else if (error == null) {
                    views.reviewAiStatus.setText(R.string.review_ai_changed_during);
                } else {
                    diagnostic("database_write", error == null ? null : error.toException());
                    views.reviewAiStatus.setText(R.string.review_ai_unsaved);
                }
            }
        }, false);
    }

    private void show(String text) {
        views.reviewAiText.setText(views.getRoot().getContext().getString(R.string.review_ai_source, text));
    }

    private void finish(int message) {
        pending = false;
        views.reviewAiButton.setEnabled(true);
        views.reviewAiStatus.setText(message);
    }
}
