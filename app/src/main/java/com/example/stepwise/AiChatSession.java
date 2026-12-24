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
import java.util.Comparator;
import org.json.JSONArray;
import org.json.JSONObject;

/** Dữ liệu chat chỉ tồn tại trong tiến trình, không gửi lại các tin trước. */
final class AiChatSession {
    static final class Message {
        final boolean user;
        final String text;
        final boolean goal;
        final GoalProposal proposal;
        Message(boolean user, String text, boolean goal) {
            this(user, text, goal, null);
        }
        Message(boolean user, String text, boolean goal, GoalProposal proposal) {
            this.user = user; this.text = text; this.goal = goal; this.proposal = proposal;
        }
    }
    static final List<Message> messages = new ArrayList<>();
    private static FirebaseAuth auth;
    private static String uid;
    private static int generation;
    private static Runnable observer;
    static boolean pending;
    static boolean error;
    static boolean invalidResponse;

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
        invalidResponse = false;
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
        pending = true; error = false; invalidResponse = false; notifyObserver();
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
            String instruction = "Trả lời tự nhiên về sức khỏe, vận động và thói quen hằng ngày. "
                    + "Không chẩn đoán, kê thuốc, đưa chỉ dẫn nguy hiểm hay coi gợi ý là tư vấn y tế cá nhân. "
                    + "Khuyến khích tìm nhân viên y tế khi phù hợp; trường hợp khẩn cấp khuyên gọi cấp cứu. "
                    + "Chỉ dùng dữ liệu đã cung cấp, nêu rõ giới hạn khi dữ liệu thiếu hoặc chỉ quan sát một phần. "
                    + "Trả JSON gồm answer là chuỗi ngắn và goal là null hoặc object gồm metric "
                    + "(steps, distance, calories), period (daily hoặc weekly), unit (steps, km hoặc kcal) "
                    + "và value là số dương; steps đi với steps và là số nguyên, distance đi với km, calories đi với kcal. "
                    + "Không tự cho dữ liệu thiếu là 0; nêu đề xuất chỉ mang tính tham khảo. Dữ liệu đầu vào: ";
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
                                messages.add(messageFromResponse(context, response.getText(), summary));
                                pending = false; error = false; notifyObserver();
                            } catch (Exception e) { failInvalid(); }
                        }
                        @Override public void onFailure(Throwable error) {
                            if (valid(expected, request)) fail();
                        }
                    }, ContextCompat.getMainExecutor(context));
        } catch (Exception e) { if (valid(expected, request)) fail(); }
    }

    private static void fail() { pending = false; error = true; notifyObserver(); }
    private static void failInvalid() { pending = false; error = true; invalidResponse = true; notifyObserver(); }

    static Message messageFromResponse(Context context, String response, JSONObject summary) throws Exception {
        JSONObject result = checkedResponse(response);
        String answer = result.getString("answer").trim();
        // Số bước đã ghi nhận không chứng minh rằng các ngày được đo đầy đủ.
        answer += "\n\n" + context.getString(R.string.chat_partial_data);
        if (result.isNull("goal")) return new Message(false, answer, false);
        JSONObject goal = result.getJSONObject("goal");
        String metric = goal.getString("metric");
        String period = goal.getString("period");
        double asked = goal.getDouble("value");
        double limited = limit(metric, period, asked, summary);
        if (limited < asked) {
            answer = "Mức AI đề xuất vượt khung an toàn nên đã được điều chỉnh.\n\n"
                    + context.getString(R.string.chat_partial_data);
        }
        GoalProposal proposal = GoalProposal.fromAi(metric, period, goal.getString("unit"), limited);
        if (proposal == null) throw new IllegalArgumentException("Invalid goal");
        String label = "steps".equals(metric) ? "bước" : "distance".equals(metric) ? "km" : "kcal";
        String value = java.math.BigDecimal.valueOf(limited)
                .stripTrailingZeros().toPlainString();
        answer += "\n\n" + context.getString(R.string.chat_proposal_value, value, label);
        LocalDate now = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        JSONObject states = summary.optJSONObject("goal_states");
        String state = states == null ? "unknown" : states.optString(metric, "unknown");
        if (!now.toString().equals(summary.optString("summary_day"))) state = "unknown";
        if ("weekly".equals(period)) {
            answer += "\n" + context.getString(R.string.chat_proposal_week_timing);
        } else if ("active".equals(state)) {
            answer += "\n" + context.getString(R.string.chat_proposal_tomorrow, now.plusDays(1));
        } else if ("none".equals(state)) {
            answer += "\n" + context.getString(R.string.chat_proposal_today, now);
        } else {
            answer += "\n" + context.getString(R.string.chat_proposal_unknown_timing);
        }
        return new Message(false, answer, true, proposal);
    }

    private static double limit(String metric, String period, double value, JSONObject summary) {
        JSONObject goals = summary.optJSONObject("weekly".equals(period)
                ? "weekly_goals_steps_meters_kcal" : "active_goals_steps_meters_kcal");
        double current = goals == null ? 0 : goals.optDouble(metric, 0);
        if ("distance".equals(metric)) current /= 1000; // mét sang km
        double max = current > 0 ? current * 1.1
                : ("steps".equals(metric) ? 9000 : "distance".equals(metric) ? 5 : 400)
                  * ("weekly".equals(period) ? 7 : 1);
        double result = Math.min(value, max);
        return "steps".equals(metric) ? Math.floor(result) : result;
    }

    static JSONObject checkedResponse(String response) throws Exception {
        JSONObject result = new JSONObject(response);
        Object answer = result.opt("answer");
        if (!(answer instanceof String) || ((String) answer).trim().isEmpty()
                || ((String) answer).trim().length() > 2000 || !result.has("goal")) {
            throw new IllegalArgumentException("Invalid response");
        }
        if (!result.isNull("goal")) {
            JSONObject goal = result.optJSONObject("goal");
            if (goal == null || !(goal.opt("metric") instanceof String)
                    || !(goal.opt("period") instanceof String) || !(goal.opt("unit") instanceof String)
                    || GoalProposal.fromAi(goal.optString("metric"), goal.optString("period"),
                    goal.optString("unit"), goal.opt("value")) == null)
                throw new IllegalArgumentException("Invalid goal");
        }
        return result;
    }

    static JSONObject summary(DataSnapshot root) throws Exception {
        ZoneId zone = ZoneId.of("Asia/Ho_Chi_Minh");
        LocalDate today = LocalDate.now(zone);
        JSONObject data = new JSONObject();
        data.put("summary_day", today.toString());
        DataSnapshot profile = root.child("profile");
        String level = profile.child("activityLevel").getValue(String.class);
        if ("low".equals(level) || "moderate".equals(level) || "high".equals(level))
            data.put("activity_level", level);
        else data.put("activity_level", JSONObject.NULL);
        JSONObject profileData = new JSONObject();
        for (String field : new String[]{"ageYears", "heightCm", "weightKg", "strideMeters"}) {
            Object value = profile.child(field).getValue();
            if (value instanceof Number && Double.isFinite(((Number) value).doubleValue())
                    && ((Number) value).doubleValue() > 0) profileData.put(field, value);
        }
        Object gender = profile.child("gender").getValue();
        if ("male".equals(gender) || "female".equals(gender) || "other".equals(gender))
            profileData.put("gender", gender);
        data.put("profile", profileData);
        data.put("scope_note", "Chỉ có dữ liệu từ hôm nay và 6 ngày trước theo Asia/Ho_Chi_Minh; không phải toàn bộ lịch sử. Tối đa 20 buổi gần nhất.");
        JSONObject steps = new JSONObject();
        for (int i = 0; i < 7; i++) {
            Object value = root.child("steps").child(today.minusDays(i).toString()).child("stepCount").getValue();
            if (AiReviewValidation.validSteps(value)) steps.put(today.minusDays(i).toString(), value);
        }
        data.put("observed_steps_last_7_days", steps);
        data.put("steps_note", "Ngày vắng chưa có dữ liệu; số bước đã quan sát có thể chưa đủ ngày.");
        int runs = 0, withDistance = 0;
        double meters = 0;
        List<JSONObject> recentRuns = new ArrayList<>();
        for (DataSnapshot run : root.child("runs").getChildren()) {
            if (!"finished".equals(run.child("status").getValue(String.class))) continue;
            Object time = run.child("startedAt").getValue();
            if (!(time instanceof Number)) continue;
            LocalDate day = Instant.ofEpochMilli(((Number) time).longValue()).atZone(zone).toLocalDate();
            if (day.isBefore(today.minusDays(6)) || day.isAfter(today)) continue;
            runs++;
            JSONObject item = new JSONObject();
            item.put("startedAt", ((Number) time).longValue());
            for (String field : new String[]{"activeSeconds", "distanceMeters", "stepCount", "averageCadence", "estimatedCalories", "runningSeconds", "walkingSeconds", "standingSeconds"}) {
                Object value = run.child(field).getValue();
                if (value instanceof Number && Double.isFinite(((Number) value).doubleValue())
                        && ((Number) value).doubleValue() >= 0) item.put(field, value);
            }
            recentRuns.add(item);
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
        recentRuns.sort(Comparator.comparingLong((JSONObject item) -> item.optLong("startedAt")).reversed());
        JSONArray runList = new JSONArray();
        for (int i = 0; i < Math.min(20, recentRuns.size()); i++) runList.put(recentRuns.get(i));
        data.put("recent_finished_runs", runList);
        data.put("runs_limit_note", "Danh sách tối đa 20 buổi gần nhất; các tổng nếu có tính từ mọi buổi finished trong phạm vi bảy ngày. Trường vắng là chưa có dữ liệu.");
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
        JSONObject weeklyGoals = new JSONObject();
        JSONObject weeklyStates = new JSONObject();
        for (String metric : new String[]{"steps", "distance", "calories"}) {
            DataSnapshot node = root.child("goals").child("weekly_" + metric);
            DataSnapshot entry = null;
            String best = null;
            for (DataSnapshot item : node.child("history").getChildren()) {
                String key = item.getKey();
                if (key == null) continue;
                try { LocalDate.parse(key); } catch (Exception ignored) { continue; }
                if (key.compareTo(today.toString()) <= 0 && (best == null || key.compareTo(best) > 0)) {
                    best = key; entry = item;
                }
            }
            String state = node.exists() ? "unknown" : "none";
            if (entry != null && "deleted".equals(entry.child("state").getValue(String.class))) state = "none";
            else if (entry != null && "active".equals(entry.child("state").getValue(String.class))) {
                Object value = entry.child("targetValue").getValue();
                if (value instanceof Number && Double.isFinite(((Number) value).doubleValue())
                        && ((Number) value).doubleValue() > 0) { weeklyGoals.put(metric, value); state = "active"; }
            }
            weeklyStates.put(metric, state);
        }
        data.put("weekly_goals_steps_meters_kcal", weeklyGoals);
        data.put("weekly_goal_states", weeklyStates);
        data.put("missing_goal_note", "Mục tiêu vắng có thể chưa được đặt hoặc thiếu lịch sử.");
        return data;
    }
}
