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
    private static final java.util.concurrent.ExecutorService SUMMARY_EXECUTOR =
            java.util.concurrent.Executors.newSingleThreadExecutor();
    private static FirebaseAuth auth;
    private static String uid;
    private static int generation;
    private static Runnable observer;
    static boolean pending;
    static boolean error;
    static boolean invalidResponse;
    private static boolean consented;
    static boolean hasConsent() { return uid != null && consented; }
    static void grantConsent() { if (uid != null) consented = true; }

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
        consented = false;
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
        readSummary(auth, expected).addOnCompleteListener(task -> {
            if (!valid(expected, request)) return;
            if (!task.isSuccessful()) { fail(); return; }
            try {
                JSONObject summary = task.getResult();
                String q = question.toLowerCase(java.util.Locale.ROOT);
                if (q.contains("thời tiết") || q.contains("nhiệt độ") || q.contains("trời mưa") || q.contains("dự báo")) {
                    android.content.SharedPreferences weather = context.getSharedPreferences("weather_cache", Context.MODE_PRIVATE);
                    int city = weather.getInt("city", 0);
                    long updated = weather.getLong("updated_" + city, 0);
                    String current = weather.getString("current_" + city, null);
                    String suggestion = weather.getString("suggest_" + city, null);
                    if (updated > 0 && current != null) {
                        JSONObject cached = new JSONObject();
                        cached.put("current", current);
                        if (suggestion != null) cached.put("suggestion", suggestion);
                        cached.put("updated_at_ms", updated);
                        cached.put("note", "Dữ liệu thời tiết đã lưu, có thể cũ; nguồn Open-Meteo.");
                        summary.put("cached_weather", cached);
                    } else summary.put("weather_note", "Chưa có dữ liệu thời tiết đã lưu.");
                }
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
                    + "Chỉ dùng dữ liệu đã cung cấp, nêu giới hạn khi câu hỏi cần dữ liệu chưa có hoặc chưa đầy đủ. "
                    + "Giúp nhận định thói quen, tiến bộ và giai đoạn luyện tập theo dữ liệu có sẵn; "
                    + "chỉ là nhận định, không khẳng định chắc thể trạng. Giải thích ngắn căn cứ, "
                    + "nếu hỏi hôm nay hãy ưu tiên đề xuất mục tiêu ngày và không tự sửa mục tiêu. "
                    + "Trả JSON gồm answer là chuỗi ngắn và goal là null hoặc object gồm metric "
                    + "(steps, distance, calories), period (daily hoặc weekly), unit (steps, km hoặc kcal) "
                    + "và value là số dương; steps đi với steps và là số nguyên, distance đi với km, calories đi với kcal. "
                    + "Không tự cho dữ liệu thiếu là 0; nêu đề xuất chỉ mang tính tham khảo. Dữ liệu đầu vào: ";
            GenerationConfig config = new GenerationConfig.Builder()
                    .setResponseMimeType("application/json").build();
            GenerativeModel model = FirebaseAI.getInstance(GenerativeBackend.googleAI())
                    .generativeModel("gemini-3.5-flash-lite", config);
            String requestText = instruction + payload.toString();
            if (requestText.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 48 * 1024) {
                if (valid(expected, request)) failInvalid();
                return;
            }
            Content content = new Content.Builder().addText(requestText).build();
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
        if (result.isNull("goal")) return new Message(false, answer, false);
        JSONObject goal = result.getJSONObject("goal");
        String metric = goal.getString("metric");
        String period = goal.getString("period");
        GoalProposal proposal = GoalProposal.fromAi(metric, period, goal.getString("unit"), goal.get("value"));
        if (proposal == null) throw new IllegalArgumentException("Invalid goal");
        String label = "steps".equals(metric) ? "bước" : "distance".equals(metric) ? "km" : "kcal";
        String value = java.math.BigDecimal.valueOf(((Number) goal.get("value")).doubleValue())
                .stripTrailingZeros().toPlainString();
        answer += "\n\n" + context.getString(R.string.chat_proposal_value, value, label);
        answer += "\n" + ("weekly".equals(period) ? "Mục tiêu tuần" : "Mục tiêu ngày")
                + ": có hiệu lực sau khi bạn xác nhận lưu và Firebase xác nhận.";
        return new Message(false, answer, true, proposal);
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

    static com.google.android.gms.tasks.Task<JSONObject> readSummary(FirebaseAuth auth, String uid) {
        com.google.firebase.database.DatabaseReference root = UserDatabase.userRoot(auth, uid);
        com.google.android.gms.tasks.Task<DataSnapshot> p = root.child("profile").get();
        com.google.android.gms.tasks.Task<DataSnapshot> g = root.child("goals").get();
        com.google.android.gms.tasks.Task<DataSnapshot> s = root.child("steps").get();
        com.google.android.gms.tasks.Task<DataSnapshot> r = root.child("runs").get();
        return com.google.android.gms.tasks.Tasks.whenAll(p, g, s, r).continueWith(SUMMARY_EXECUTOR, task -> {
            if (!task.isSuccessful()) throw task.getException();
            return summary(p.getResult(), g.getResult(), s.getResult(), r.getResult());
        });
    }

    static JSONObject summary(DataSnapshot root) throws Exception {
        return summary(root.child("profile"), root.child("goals"), root.child("steps"), root.child("runs"));
    }

    private static JSONObject summary(DataSnapshot profile, DataSnapshot allGoals,
                                      DataSnapshot allSteps, DataSnapshot allRuns) throws Exception {
        ZoneId zone = ZoneId.of("Asia/Ho_Chi_Minh");
        LocalDate today = LocalDate.now(zone);
        JSONObject data = new JSONObject();
        data.put("summary_day", today.toString());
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
        data.put("scope_note", "Tổng hợp toàn bộ bản ghi hợp lệ đến hôm nay; các ngày quan sát có thể không đầy đủ. Chi tiết bước tối đa 28 ngày, chi tiết 20 buổi gần nhất.");
        JSONObject steps = new JSONObject();
        for (int i = 0; i < 28; i++) {
            Object value = allSteps.child(today.minusDays(i).toString()).child("stepCount").getValue();
            if (AiReviewValidation.validSteps(value)) steps.put(today.minusDays(i).toString(), value);
        }
        data.put("observed_steps_last_28_days", steps);
        data.put("steps_note", "Ngày vắng chưa có dữ liệu; số bước đã quan sát có thể chưa đủ ngày.");
        AiHistoryStats stats = new AiHistoryStats(today);
        for (DataSnapshot item : allSteps.getChildren()) {
            try { stats.addSteps(LocalDate.parse(item.getKey()), item.child("stepCount").getValue()); }
            catch (RuntimeException ignored) { }
        }
        int runs = 0, withDistance = 0, invalidRunDates = 0;
        double meters = 0;
        java.util.PriorityQueue<JSONObject> recentRuns = new java.util.PriorityQueue<>(
                Comparator.comparingLong(item -> item.optLong("startedAt")));
        for (DataSnapshot run : allRuns.getChildren()) {
            if (!"finished".equals(run.child("status").getValue(String.class))) continue;
            Object time = run.child("startedAt").getValue();
            if (!(time instanceof Number) || !Double.isFinite(((Number) time).doubleValue())
                    || ((Number) time).doubleValue() < 0
                    || ((Number) time).doubleValue() != Math.floor(((Number) time).doubleValue())) {
                invalidRunDates++; continue;
            }
            LocalDate day;
            try { day = Instant.ofEpochMilli(((Number) time).longValue()).atZone(zone).toLocalDate(); }
            catch (RuntimeException invalid) { invalidRunDates++; continue; }
            if (day.isAfter(today)) continue;
            stats.addRun(day, run.child("distanceMeters").getValue(), run.child("activeSeconds").getValue(), run.child("estimatedCalories").getValue());
            runs++;
            JSONObject item = new JSONObject();
            item.put("startedAt", ((Number) time).longValue());
            for (String field : new String[]{"activeSeconds", "distanceMeters", "stepCount", "averageCadence", "estimatedCalories", "runningSeconds", "walkingSeconds", "standingSeconds"}) {
                Object value = run.child(field).getValue();
                if (value instanceof Number && Double.isFinite(((Number) value).doubleValue())
                        && ((Number) value).doubleValue() >= 0) {
                    double n = ((Number) value).doubleValue();
                    boolean whole = field.endsWith("Seconds") || "stepCount".equals(field);
                    if (!whole || n == Math.floor(n)) item.put(field, value);
                }
            }
            recentRuns.add(item);
            if (recentRuns.size() > 20) recentRuns.poll();
            Object distance = run.child("distanceMeters").getValue();
            if (distance instanceof Number && Double.isFinite(((Number) distance).doubleValue())
                    && ((Number) distance).doubleValue() >= 0) {
                meters += ((Number) distance).doubleValue(); withDistance++;
            }
        }
        data.put("history_totals", stats.toJson());
        data.put("finished_runs_with_invalid_date", invalidRunDates);
        if (allRuns.exists()) {
            data.put("finished_runs_known", runs);
            if (withDistance > 0) data.put("known_run_distance_meters", meters);
            data.put("runs_with_distance", withDistance);
        } else data.put("runs_note", "Chưa có dữ liệu buổi chạy.");
        List<JSONObject> orderedRuns = new ArrayList<>(recentRuns);
        orderedRuns.sort(Comparator.comparingLong((JSONObject item) -> item.optLong("startedAt")).reversed());
        JSONArray runList = new JSONArray();
        for (JSONObject item : orderedRuns) runList.put(item);
        data.put("recent_finished_runs", runList);
        data.put("runs_limit_note", "Danh sách tối đa 20 buổi gần nhất; tổng hợp dùng mọi buổi finished có ngày hợp lệ đến hôm nay. Trường vắng là chưa có dữ liệu.");
        data.put("distance_note", "Quãng đường chỉ từ buổi đã lưu và có thể chưa đầy đủ.");
        JSONObject goals = new JSONObject();
        JSONObject goalStates = new JSONObject();
        for (String metric : new String[]{"steps", "distance", "calories"}) {
            DataSnapshot goalNode = allGoals.child("daily_" + metric);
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
            DataSnapshot node = allGoals.child("weekly_" + metric);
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
