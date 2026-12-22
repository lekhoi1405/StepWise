package com.example.stepwise;

import android.content.Context;
import androidx.core.content.ContextCompat;
import com.google.common.util.concurrent.FutureCallback;
import com.google.common.util.concurrent.Futures;
import com.google.firebase.ai.FirebaseAI;
import com.google.firebase.ai.GenerativeModel;
import com.google.firebase.ai.java.GenerativeModelFutures;
import com.google.firebase.ai.type.Content;
import com.google.firebase.ai.type.GenerationConfig;
import com.google.firebase.ai.type.GenerateContentResponse;
import com.google.firebase.ai.type.GenerativeBackend;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONObject;

/** Dữ liệu chat chỉ tồn tại trong tiến trình, không gửi lại các tin trước. */
final class AiChatSession {
    static final class Message {
        final boolean user;
        final String text;
        final boolean goal;
        Message(boolean user, String text, boolean goal) {
            this.user = user; this.text = text; this.goal = goal;
        }
    }
    static final List<Message> messages = new ArrayList<>();
    private static FirebaseAuth auth;
    private static String uid;
    private static int generation;
    private static Runnable observer;
    static boolean pending;
    static boolean error;

    static void bind(FirebaseAuth instance) {
        if (instance == null) return;
        if (auth != instance) {
            auth = instance;
            auth.addAuthStateListener(a -> updateUid(a.getCurrentUser()));
        }
        updateUid(instance.getCurrentUser());
    }

    private static void updateUid(FirebaseUser user) {
        String next = user == null ? null : user.getUid();
        if (!java.util.Objects.equals(uid, next)) {
            clear();
            uid = next;
        }
    }

    static void clear() {
        generation++;
        messages.clear();
        pending = false;
        error = false;
        uid = null;
        notifyObserver();
    }

    static boolean valid(String expected, int request) {
        return auth != null && expected != null && expected.equals(uid)
                && UserDatabase.ownsProfile(auth, expected) && request == generation;
    }
    static void observe(Runnable listener) { observer = listener; }
    private static void notifyObserver() { if (observer != null) observer.run(); }

    static void send(Context context, String question) {
        if (pending || uid == null || !UserDatabase.ownsProfile(auth, uid)) return;
        String expected = uid;
        int request = generation;
        messages.add(new Message(true, question, false));
        pending = true; error = false; notifyObserver();
        UserDatabase.userRoot(auth, expected).get().addOnCompleteListener(task -> {
            if (!valid(expected, request)) return;
            if (!task.isSuccessful()) { fail(); return; }
            try {
                JSONObject summary = summary(task.getResult());
                StepWiseAppCheck.install();
                com.google.firebase.appcheck.FirebaseAppCheck.getInstance()
                        .getAppCheckToken(false).addOnCompleteListener(tokenTask -> {
                    if (!valid(expected, request)) return;
                    if (!tokenTask.isSuccessful() || tokenTask.getResult() == null
                            || tokenTask.getResult().getToken().isEmpty()) { fail(); return; }
                    call(context.getApplicationContext(), question, summary, expected, request);
                });
            } catch (Exception e) { fail(); }
        });
    }

    private static void call(Context context, String question, JSONObject summary,
                             String expected, int request) {
        try {
            JSONObject payload = new JSONObject();
            payload.put("question", question);
            payload.put("activity_summary", summary);
            String instruction = "Chỉ hỗ trợ vận động, không chẩn đoán hay tư vấn y khoa. "
                    + "Trả JSON gồm answer là chuỗi ngắn và goal là null hoặc object gồm metric "
                    + "(steps, distance, calories) và value là số dương; distance tính bằng km, "
                    + "calories tính bằng kcal, steps là số nguyên. Không tự cho dữ liệu thiếu là 0. "
                    + "Nếu không đủ cơ sở đề xuất thì goal phải là null. Dữ liệu đầu vào: ";
            GenerationConfig config = new GenerationConfig.Builder()
                    .setResponseMimeType("application/json").build();
            GenerativeModel model = FirebaseAI.getInstance(GenerativeBackend.googleAI())
                    .generativeModel("gemini-3.5-flash-lite", config);
            Content content = new Content.Builder().addText(instruction + payload.toString()).build();
            Futures.addCallback(GenerativeModelFutures.from(model).generateContent(content),
                    new FutureCallback<GenerateContentResponse>() {
                        @Override public void onSuccess(GenerateContentResponse response) {
                            if (!valid(expected, request)) return;
                            try {
                                JSONObject result = checkedResponse(response.getText());
                                String answer = result.getString("answer").trim();
                                JSONObject observed = summary.optJSONObject("observed_steps_last_7_days");
                                if (observed == null || observed.length() < 7 || summary.has("runs_note")) {
                                    answer += "\n\n" + context.getString(R.string.chat_partial_data);
                                }
                                boolean hasGoal = !result.isNull("goal");
                                if (hasGoal) {
                                    JSONObject goal = result.getJSONObject("goal");
                                    String metric = goal.getString("metric");
                                    String unit = "steps".equals(metric) ? "bước"
                                            : "distance".equals(metric) ? "km" : "kcal";
                                    String value = java.math.BigDecimal.valueOf(
                                            ((Number) goal.get("value")).doubleValue())
                                            .stripTrailingZeros().toPlainString();
                                    answer += "\n\nĐề xuất: " + value + " " + unit;
                                    String state = summary.getJSONObject("goal_states").optString(metric, "unknown");
                                    LocalDate now = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
                                    if (!now.toString().equals(summary.optString("summary_day"))) state = "unknown";
                                    if ("active".equals(state))
                                        answer += "\nDự kiến áp dụng từ ngày mai (" + now.plusDays(1) + ").";
                                    else if ("none".equals(state))
                                        answer += "\nDự kiến áp dụng từ hôm nay (" + now + ").";
                                    else
                                        answer += "\nChưa xác định được ngày hiệu lực; kiểm tra trong Mục tiêu.";
                                }
                                messages.add(new Message(false, answer, hasGoal));
                                pending = false; error = false; notifyObserver();
                            } catch (Exception e) { fail(); }
                        }
                        @Override public void onFailure(Throwable error) {
                            if (valid(expected, request)) fail();
                        }
                    }, ContextCompat.getMainExecutor(context));
        } catch (Exception e) { if (valid(expected, request)) fail(); }
    }

    private static void fail() { pending = false; error = true; notifyObserver(); }

    static JSONObject checkedResponse(String response) throws Exception {
        JSONObject result = new JSONObject(response);
        Object answer = result.opt("answer");
        if (!(answer instanceof String) || ((String) answer).trim().isEmpty()
                || ((String) answer).trim().length() > 2000 || !result.has("goal")) {
            throw new IllegalArgumentException("Invalid response");
        }
        if (!result.isNull("goal")) {
            JSONObject goal = result.optJSONObject("goal");
            if (goal == null || !AiChatValidation.goal(goal.optString("metric"), goal.opt("value")))
                throw new IllegalArgumentException("Invalid goal");
        }
        return result;
    }

    private static JSONObject summary(DataSnapshot root) throws Exception {
        ZoneId zone = ZoneId.of("Asia/Ho_Chi_Minh");
        LocalDate today = LocalDate.now(zone);
        JSONObject data = new JSONObject();
        data.put("summary_day", today.toString());
        String level = root.child("profile").child("activityLevel").getValue(String.class);
        if ("low".equals(level) || "moderate".equals(level) || "high".equals(level))
            data.put("activity_level", level);
        else data.put("activity_level", JSONObject.NULL);
        JSONObject steps = new JSONObject();
        for (int i = 1; i <= 7; i++) {
            Object value = root.child("steps").child(today.minusDays(i).toString()).child("stepCount").getValue();
            if (AiReviewValidation.validSteps(value)) steps.put(today.minusDays(i).toString(), value);
        }
        data.put("observed_steps_last_7_days", steps);
        data.put("steps_note", "Ngày vắng chưa có dữ liệu; số bước đã quan sát có thể chưa đủ ngày.");
        int runs = 0, withDistance = 0;
        double meters = 0;
        for (DataSnapshot run : root.child("runs").getChildren()) {
            if (!"finished".equals(run.child("status").getValue(String.class))) continue;
            Object time = run.child("startedAt").getValue();
            if (!(time instanceof Number)) continue;
            LocalDate day = Instant.ofEpochMilli(((Number) time).longValue()).atZone(zone).toLocalDate();
            if (day.isBefore(today.minusDays(7)) || !day.isBefore(today)) continue;
            runs++;
            Object distance = run.child("distanceMeters").getValue();
            if (distance instanceof Number && Double.isFinite(((Number) distance).doubleValue())
                    && ((Number) distance).doubleValue() >= 0) {
                meters += ((Number) distance).doubleValue(); withDistance++;
            }
        }
        if (root.child("runs").exists()) {
            data.put("finished_runs_known", runs);
            if (withDistance > 0) data.put("known_run_distance_meters", meters);
            data.put("runs_with_distance", withDistance);
        } else data.put("runs_note", "Chưa có dữ liệu buổi chạy.");
        data.put("distance_note", "Quãng đường chỉ từ buổi đã lưu và có thể chưa đầy đủ.");
        JSONObject goals = new JSONObject();
        JSONObject goalStates = new JSONObject();
        for (String metric : new String[]{"steps", "distance", "calories"}) {
            DataSnapshot goalNode = root.child("goals").child("daily_" + metric);
            DataSnapshot history = goalNode.child("history");
            String best = null;
            DataSnapshot entry = null;
            for (DataSnapshot item : history.getChildren()) {
                String key = item.getKey();
                if (key == null) continue;
                try { LocalDate.parse(key); } catch (Exception e) { continue; }
                if (key.compareTo(today.toString()) <= 0 && (best == null || key.compareTo(best) > 0)) {
                    best = key; entry = item;
                }
            }
            String goalState = !goalNode.exists() ? "none" : "unknown";
            if (entry != null && "deleted".equals(entry.child("state").getValue(String.class))) {
                goalState = "none";
            } else if (entry != null && "active".equals(entry.child("state").getValue(String.class))) {
                Object target = entry.child("targetValue").getValue();
                if (target instanceof Number && Double.isFinite(((Number) target).doubleValue())
                        && ((Number) target).doubleValue() > 0) {
                    goals.put(metric, target);
                    goalState = "active";
                }
            }
            goalStates.put(metric, goalState);
        }
        data.put("active_goals_steps_meters_kcal", goals);
        data.put("goal_states", goalStates);
        data.put("missing_goal_note", "Mục tiêu vắng có thể chưa được đặt hoặc thiếu lịch sử.");
        return data;
    }
}
