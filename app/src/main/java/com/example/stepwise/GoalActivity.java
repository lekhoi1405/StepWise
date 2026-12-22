package com.example.stepwise;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import androidx.lifecycle.MutableLiveData;

import com.example.stepwise.databinding.ActivityGoalBinding;
import com.example.stepwise.databinding.ViewStepwiseGoalBinding;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.MutableData;
import com.google.firebase.database.Transaction;
import com.google.firebase.database.ValueEventListener;

import java.text.DecimalFormatSymbols;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public final class GoalActivity extends AppCompatActivity {
    private static final String[] METRICS = {"steps", "distance", "calories"};
    private static final int[] LABELS = {R.string.goal_steps, R.string.goal_distance, R.string.goal_calories};
    private ActivityGoalBinding binding;
    private final ViewStepwiseGoalBinding[] cards = new ViewStepwiseGoalBinding[3];
    private FirebaseAuth auth;
    private String uid;
    private DatabaseReference root;
    private DatabaseReference connection;
    private DatabaseReference offsetRef;
    private ValueEventListener rootListener;
    private ValueEventListener connectionListener;
    private ValueEventListener offsetListener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean started;
    private volatile boolean connected;
    private volatile Long offset;
    private DataSnapshot data;
    private LocalDate displayedDay;
    private SaveState saveState;

    public static final class SaveState extends ViewModel {
        boolean pending;
        boolean uncertain;
        final MutableLiveData<Integer> changes = new MutableLiveData<>(0);

        void notifyChanged() {
            Integer version = changes.getValue();
            changes.setValue(version == null ? 1 : version + 1);
        }
    }

    private final FirebaseAuth.AuthStateListener authListener = session -> {
        FirebaseUser user = session.getCurrentUser();
        if (started && (user == null || !user.getUid().equals(uid))) {
            binding.getRoot().setVisibility(View.INVISIBLE);
            finish();
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        EdgeToEdge.enable(this);
        binding = ActivityGoalBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (view, insets) -> {
            Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return insets;
        });
        auth = FirebaseAuth.getInstance();
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) { finish(); return; }
        uid = user.getUid();
        saveState = new ViewModelProvider(this).get(SaveState.class);
        saveState.changes.observe(this, ignored -> render());
        binding.goalsToolbar.setNavigationOnClickListener(v -> finish());
        binding.goalsRetry.setOnClickListener(v -> reload());
        for (int i = 0; i < cards.length; i++) {
            final int index = i;
            cards[i] = ViewStepwiseGoalBinding.inflate(getLayoutInflater(), binding.goalsContainer, true);
            cards[i].goalName.setText(i == 1
                    ? getString(R.string.goal_distance, Units.label(Units.isMile(this)))
                    : getString(LABELS[i]));
            cards[i].goalSave.setOnClickListener(v -> save(index));
            cards[i].goalDelete.setOnClickListener(v -> new MaterialAlertDialogBuilder(this)
                    .setMessage(R.string.goal_delete_confirm)
                    .setNegativeButton(R.string.goal_cancel, null)
                    .setPositiveButton(R.string.goal_confirm, (dialog, which) -> mutate(index, "delete", 0))
                    .show());
            cards[i].goalCancelPending.setOnClickListener(v -> mutate(index, "cancel", 0));
        }
        setEnabled(false);
    }

    @Override protected void onStart() {
        super.onStart();
        if (auth == null || !UserDatabase.ownsProfile(auth, uid)) { finish(); return; }
        started = true;
        binding.getRoot().setVisibility(View.INVISIBLE);
        auth.addAuthStateListener(authListener);
        root = UserDatabase.userRoot(auth, uid);
        connection = UserDatabase.connectionStatus();
        offsetRef = UserDatabase.serverTimeOffset();
        connectionListener = listener(snapshot -> {
            connected = Boolean.TRUE.equals(snapshot.getValue(Boolean.class));
            offset = null;
            if (connected) {
                offsetRef.removeEventListener(offsetListener);
                offsetRef.addValueEventListener(offsetListener);
            }
            render();
        });
        offsetListener = listener(snapshot -> {
            Number value = number(snapshot.getValue());
            if (connected && value != null) offset = value.longValue();
            render();
        });
        rootListener = listener(snapshot -> {
            data = snapshot;
            render();
        });
        connection.addValueEventListener(connectionListener);
        root.addValueEventListener(rootListener);
    }

    private interface SnapshotAction { void accept(DataSnapshot snapshot); }

    private ValueEventListener listener(SnapshotAction action) {
        return new ValueEventListener() {
            @Override public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (valid()) action.accept(snapshot);
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {
                if (valid()) {
                    binding.goalsStatus.setText(R.string.goals_error);
                    binding.goalsRetry.setVisibility(View.VISIBLE);
                    setEnabled(false);
                    binding.getRoot().setVisibility(View.VISIBLE);
                }
            }
        };
    }

    @Override protected void onStop() {
        started = false;
        handler.removeCallbacksAndMessages(null);
        if (root != null && rootListener != null) root.removeEventListener(rootListener);
        if (connection != null && connectionListener != null) connection.removeEventListener(connectionListener);
        if (offsetRef != null && offsetListener != null) offsetRef.removeEventListener(offsetListener);
        if (auth != null) auth.removeAuthStateListener(authListener);
        data = null;
        offset = null;
        connected = false;
        super.onStop();
    }

    private boolean valid() {
        return started && UserDatabase.ownsProfile(auth, uid);
    }

    private LocalDate today() {
        Long currentOffset = offset;
        if (!connected || currentOffset == null) return null;
        return Instant.ofEpochMilli(System.currentTimeMillis() + currentOffset)
                .atZone(GoalHistory.ZONE).toLocalDate();
    }

    private void reload() {
        if (!valid()) return;
        root.removeEventListener(rootListener);
        data = null;
        binding.goalsStatus.setText(R.string.goals_loading);
        binding.goalsRetry.setVisibility(View.GONE);
        root.addValueEventListener(rootListener);
    }

    private void render() {
        if (!valid()) return;
        binding.getRoot().setVisibility(View.VISIBLE);
        LocalDate day = today();
        if (saveState.pending) {
            binding.goalsStatus.setText(connected ? R.string.goals_saving : R.string.goals_unconfirmed);
            setEnabled(false);
            return;
        }
        if (data == null || day == null) {
            binding.goalsStatus.setText(connected ? R.string.goals_loading : R.string.goals_error);
            binding.goalsRetry.setVisibility(connected ? View.GONE : View.VISIBLE);
            setEnabled(false);
            return;
        }
        displayedDay = day;
        binding.goalsStatus.setText(saveState.uncertain ? R.string.goals_unconfirmed : R.string.goals_title);
        binding.goalsRetry.setVisibility(View.GONE);
        for (int i = 0; i < cards.length; i++) renderCard(i, day);
        setEnabled(true);
        handler.removeCallbacksAndMessages(null);
        long next = day.plusDays(1).atStartOfDay(GoalHistory.ZONE).toInstant().toEpochMilli();
        handler.postDelayed(this::render, Math.max(1000, next - (System.currentTimeMillis() + offset)));
    }

    private GoalHistory history(DataSnapshot node) {
        Map<LocalDate, GoalHistory.Entry> entries = new HashMap<>();
        for (DataSnapshot item : node.child("history").getChildren()) {
            try {
                LocalDate date = LocalDate.parse(item.getKey());
                String state = item.child("state").getValue(String.class);
                Number target = number(item.child("targetValue").getValue());
                if ("deleted".equals(state)) entries.put(date, new GoalHistory.Entry(false, 0));
                else if ("active".equals(state) && target != null)
                    entries.put(date, new GoalHistory.Entry(true, target.doubleValue()));
            } catch (RuntimeException ignored) {
                // Invalid history is not converted into a fabricated goal.
            }
        }
        return new GoalHistory(entries);
    }

    private void renderCard(int index, LocalDate day) {
        ViewStepwiseGoalBinding card = cards[index];
        DataSnapshot node = data.child("goals").child("daily_" + METRICS[index]);
        boolean legacy = node.exists() && !node.child("history").exists();
        GoalHistory values = history(node);
        GoalHistory.Entry current = values.at(day);
        GoalHistory.Entry next = values.pending(day);
        if (legacy) {
            Number old = number(node.child("targetValue").getValue());
            card.goalCurrent.setText(getString(R.string.goals_legacy)
                    + (old == null ? "" : " " + format(index, old.doubleValue())));
        } else {
            card.goalCurrent.setText(current == null || !current.active
                    ? getString(R.string.goal_empty) : format(index, current.target));
        }
        card.goalPending.setVisibility(next == null ? View.GONE : View.VISIBLE);
        if (next != null) card.goalPending.setText(next.active
                ? getString(R.string.goal_pending, day.plusDays(1), format(index, next.target))
                : getString(R.string.goal_pending_delete, day.plusDays(1)));
        card.goalDelete.setVisibility(!legacy && current != null && current.active ? View.VISIBLE : View.GONE);
        card.goalCancelPending.setVisibility(!legacy && next != null ? View.VISIBLE : View.GONE);
        card.goalInputLayout.setEnabled(!legacy);
        card.goalSave.setEnabled(!legacy);
        if (index == 0 && current == null && card.goalInput.getText().length() == 0) {
            String level = data.child("profile").child("activityLevel").getValue(String.class);
            if ("low".equals(level)) card.goalInput.setText("5000");
            if ("moderate".equals(level)) card.goalInput.setText("7000");
            if ("high".equals(level)) card.goalInput.setText("9000");
        }
        card.goalProgress.setText(progress(index, day));
    }

    private String progress(int index, LocalDate day) {
        if (index == 0) {
            Number value = number(data.child("steps").child(day.toString()).child("stepCount").getValue());
            return value == null || value.longValue() < 0 ? getString(R.string.goal_missing)
                    : format(index, value.doubleValue()) + "\n" + getString(R.string.goal_steps_partial);
        }
        if (index == 2) {
            double kcal = 0;
            boolean foundCalories = false;
            for (DataSnapshot run : data.child("runs").getChildren()) {
                Number start = number(run.child("startedAt").getValue());
                Number calories = number(run.child("estimatedCalories").getValue());
                if (!"finished".equals(run.child("status").getValue(String.class))
                        || start == null || calories == null) continue;
                LocalDate runDay = Instant.ofEpochMilli(start.longValue())
                        .atZone(GoalHistory.ZONE).toLocalDate();
                double value = calories.doubleValue();
                if (day.equals(runDay) && Double.isFinite(value) && value >= 0) {
                    kcal += value;
                    foundCalories = true;
                }
            }
            return foundCalories
                    ? format(index, kcal) + "\n" + getString(R.string.goal_calories_partial)
                    : getString(R.string.goal_missing);
        }
        double sum = 0;
        boolean found = false;
        for (DataSnapshot run : data.child("runs").getChildren()) {
            Number start = number(run.child("startedAt").getValue());
            Number distance = number(run.child("distanceMeters").getValue());
            if (!"finished".equals(run.child("status").getValue(String.class))
                    || start == null || distance == null) continue;
            LocalDate runDay = Instant.ofEpochMilli(start.longValue()).atZone(GoalHistory.ZONE).toLocalDate();
            double meters = distance.doubleValue();
            if (day.equals(runDay) && Double.isFinite(meters) && meters >= 0) {
                sum += meters;
                found = true;
            }
        }
        return found ? format(index, sum) + "\n" + getString(R.string.goal_distance_partial)
                : getString(R.string.goal_missing);
    }

    private String format(int index, double value) {
        if (index == 1) {
            return Units.distance(value, Units.isMile(this));
        }
        return String.format(Locale.getDefault(), index == 0 ? "%.0f bước" : "%.2f kcal", value);
    }

    private static Number number(Object value) {
        return value instanceof Number ? (Number) value : null;
    }

    private void save(int index) {
        String raw = cards[index].goalInput.getText().toString().trim();
        char decimal = DecimalFormatSymbols.getInstance().getDecimalSeparator();
        String separator = java.util.regex.Pattern.quote(String.valueOf(decimal));
        if (!raw.matches(index == 0 ? "[0-9]+" : "[0-9]+(" + separator + "[0-9]+)?")) {
            cards[index].goalInputLayout.setError(getString(R.string.goal_invalid));
            return;
        }
        try {
            double value = Double.parseDouble(raw.replace(decimal, '.'));
            if (index == 1) value = Units.toMeters(value, Units.isMile(this));
            if (!Double.isFinite(value) || value <= 0) throw new NumberFormatException();
            cards[index].goalInputLayout.setError(null);
            mutate(index, "set", value);
        } catch (NumberFormatException error) {
            cards[index].goalInputLayout.setError(getString(R.string.goal_invalid));
        }
    }

    private void setEnabled(boolean enabled) {
        for (int i = 0; i < cards.length; i++) {
            boolean legacy = data != null && data.child("goals").child("daily_" + METRICS[i]).exists()
                    && !data.child("goals").child("daily_" + METRICS[i]).child("history").exists();
            cards[i].goalInputLayout.setEnabled(enabled && !legacy);
            cards[i].goalSave.setEnabled(enabled && !legacy);
            cards[i].goalDelete.setEnabled(enabled && !legacy);
            cards[i].goalCancelPending.setEnabled(enabled && !legacy);
        }
    }

    private void mutate(int index, String action, double value) {
        LocalDate requestDay = today();
        if (!valid() || saveState.pending || requestDay == null || !requestDay.equals(displayedDay)) {
            binding.goalsStatus.setText(R.string.goals_stale);
            return;
        }
        saveState.pending = true;
        saveState.uncertain = false;
        render();
        String metric = METRICS[index];
        root.child("goals").child("daily_" + metric).runTransaction(new Transaction.Handler() {
            @NonNull @Override public Transaction.Result doTransaction(@NonNull MutableData current) {
                if (!UserDatabase.ownsProfile(auth, uid) || !requestDay.equals(today())) return Transaction.abort();
                if (current.getValue() != null && current.child("history").getValue() == null) return Transaction.abort();
                Map<LocalDate, GoalHistory.Entry> entries = new HashMap<>();
                try {
                    for (MutableData entry : current.child("history").getChildren()) {
                        LocalDate date = LocalDate.parse(entry.getKey());
                        String state = entry.child("state").getValue(String.class);
                        Number target = number(entry.child("targetValue").getValue());
                        if ("deleted".equals(state)) entries.put(date, new GoalHistory.Entry(false, 0));
                        else if ("active".equals(state) && target != null)
                            entries.put(date, new GoalHistory.Entry(true, target.doubleValue()));
                        else return Transaction.abort();
                    }
                    GoalHistory values = new GoalHistory(entries);
                    if ("set".equals(action)) values.set(requestDay, value);
                    else if ("delete".equals(action)) values.scheduleDelete(requestDay);
                    else values.cancelPending(requestDay);
                    current.child("goalId").setValue("daily_" + metric);
                    current.child("metric").setValue(metric);
                    current.child("period").setValue("daily");
                    Map<String, Object> history = new HashMap<>();
                    for (Map.Entry<LocalDate, GoalHistory.Entry> entry : values.snapshot().entrySet()) {
                        Map<String, Object> fields = new HashMap<>();
                        fields.put("state", entry.getValue().active ? "active" : "deleted");
                        if (entry.getValue().active) fields.put("targetValue", entry.getValue().target);
                        history.put(entry.getKey().toString(), fields);
                    }
                    current.child("history").setValue(history);
                    return Transaction.success(current);
                } catch (RuntimeException error) {
                    return Transaction.abort();
                }
            }
            @Override public void onComplete(DatabaseError error, boolean committed, DataSnapshot snapshot) {
                saveState.pending = false;
                if (!UserDatabase.ownsProfile(auth, uid)) return;
                LocalDate now = today();
                saveState.uncertain = committed && (now == null || !requestDay.equals(now));
                saveState.notifyChanged();
                if (!valid()) return;
                render();
                binding.goalsStatus.setText(error != null ? R.string.goals_error
                        : !committed || saveState.uncertain ? R.string.goals_stale : R.string.goals_saved);
                if (error != null || !committed) binding.goalsRetry.setVisibility(View.VISIBLE);
            }
        }, false);
    }
}

