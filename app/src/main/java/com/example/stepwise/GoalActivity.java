package com.example.stepwise;

import android.os.Bundle;
import android.content.Context;
import android.content.Intent;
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
import java.util.ArrayList;
import java.util.List;

public final class GoalActivity extends AppCompatActivity {
    private static final String PROPOSAL_UID = "proposal_uid";
    private static final String PROPOSAL_METRIC = "proposal_metric";
    private static final String PROPOSAL_PERIOD = "proposal_period";
    private static final String PROPOSAL_TARGET = "proposal_target";
    private static final String PROPOSAL_INPUT = "proposal_input";
    private static final String[] METRICS = {"steps", "distance", "calories"};
    private static final int[] LABELS = {R.string.goal_steps, R.string.goal_distance, R.string.goal_calories};
    private ActivityGoalBinding binding;
    private final ViewStepwiseGoalBinding[] cards = new ViewStepwiseGoalBinding[3];
    private final ViewStepwiseGoalBinding[] weeklyCards = new ViewStepwiseGoalBinding[3];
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
    private GoalProposal proposal;
    private int proposalIndex = -1;

    static Intent proposalIntent(Context context, String owner, GoalProposal value) {
        return new Intent(context, GoalActivity.class).putExtra(PROPOSAL_UID, owner)
                .putExtra(PROPOSAL_METRIC, value.metric).putExtra(PROPOSAL_PERIOD, value.period)
                .putExtra(PROPOSAL_TARGET, value.target);
    }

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
        MainNavigation.setup(this, findViewById(R.id.bottom_navigation), R.id.nav_goals,
                false, () -> saveState.pending);
        saveState.changes.observe(this, ignored -> render());
        binding.goalsToolbar.setNavigationOnClickListener(v -> finish());
        binding.goalsRetry.setOnClickListener(v -> reload());
        for (int i = 0; i < cards.length; i++) {
            final int index = i;
            cards[i] = ViewStepwiseGoalBinding.inflate(getLayoutInflater(), binding.goalsContainer, true);
            cards[i].goalName.setText(i == 1
                    ? getString(R.string.goal_distance, Units.label(Units.isMile(this)))
                    : getString(LABELS[i]));
            cards[i].goalSave.setOnClickListener(v -> {
                if (data != null && displayedDay != null && history(data.child("goals")
                        .child("daily_" + METRICS[index])).pending(displayedDay) != null) {
                    new MaterialAlertDialogBuilder(this).setMessage(R.string.goal_pending_preserved)
                            .setNegativeButton(android.R.string.cancel, null)
                            .setPositiveButton(R.string.goal_confirm, (dialog, which) -> save(index)).show();
                } else save(index);
            });
            cards[i].goalDelete.setOnClickListener(v -> new MaterialAlertDialogBuilder(this)
                    .setMessage(R.string.goal_delete_immediate_confirm)
                    .setNegativeButton(R.string.goal_cancel, null)
                    .setPositiveButton(R.string.goal_confirm, (dialog, which) -> mutate(index, "delete", 0))
                    .show());
            cards[i].goalCancelPending.setOnClickListener(v -> mutate(index, "cancel", 0));

            weeklyCards[i] = ViewStepwiseGoalBinding.inflate(
                    getLayoutInflater(), binding.weeklyGoalsContainer, true);
            weeklyCards[i].goalName.setText(i == 1
                    ? getString(R.string.goal_distance, Units.label(Units.isMile(this)))
                    : getString(LABELS[i]));
            weeklyCards[i].goalPending.setVisibility(View.GONE);
            weeklyCards[i].goalCancelPending.setVisibility(View.GONE);
            weeklyCards[i].goalDelete.setText(R.string.weekly_goal_delete);
            weeklyCards[i].goalSave.setOnClickListener(v -> saveWeekly(index));
            weeklyCards[i].goalDelete.setOnClickListener(v -> new MaterialAlertDialogBuilder(this)
                    .setMessage(R.string.weekly_goal_delete_confirm)
                    .setNegativeButton(R.string.goal_cancel, null)
                    .setPositiveButton(R.string.goal_confirm, (dialog, which) -> mutateWeekly(index, false, 0))
                    .show());
        }
        binding.goalTabs.addOnButtonCheckedListener((group, checkedId, checked) -> {
            if (checked) showGoalPeriod(checkedId == R.id.goal_tab_week);
        });
        binding.goalTabs.check(R.id.goal_tab_day);
        readProposal(state);
        setEnabled(false);
    }

    private void showGoalPeriod(boolean weekly) {
        binding.goalsContainer.setVisibility(weekly ? View.GONE : View.VISIBLE);
        binding.dailyExplanation.setVisibility(weekly ? View.GONE : View.VISIBLE);
        binding.weeklySection.setVisibility(weekly ? View.VISIBLE : View.GONE);
    }

    private void readProposal(Bundle state) {
        if (!uid.equals(getIntent().getStringExtra(PROPOSAL_UID))) return;
        proposal = GoalProposal.fromStoredUnits(getIntent().getStringExtra(PROPOSAL_METRIC),
                getIntent().getStringExtra(PROPOSAL_PERIOD),
                getIntent().getDoubleExtra(PROPOSAL_TARGET, Double.NaN));
        if (proposal == null) return;
        for (int i = 0; i < METRICS.length; i++) {
            if (METRICS[i].equals(proposal.metric)) proposalIndex = i;
        }
        if (proposalIndex < 0) { proposal = null; return; }
        binding.goalTabs.check("weekly".equals(proposal.period) ? R.id.goal_tab_week : R.id.goal_tab_day);
        ViewStepwiseGoalBinding card = "weekly".equals(proposal.period)
                ? weeklyCards[proposalIndex] : cards[proposalIndex];
        String value = state == null ? null : state.getString(PROPOSAL_INPUT);
        if (value == null) {
            java.text.DecimalFormat formatter = new java.text.DecimalFormat("0.################",
                    DecimalFormatSymbols.getInstance(getResources().getConfiguration().getLocales().get(0)));
            formatter.setGroupingUsed(false);
            value = formatter.format(proposal.displayValue(Units.isMile(this)));
        }
        card.goalInput.setText(value);
        binding.goalProposalInfo.setVisibility(View.VISIBLE);
        binding.goalProposalInfo.setText(R.string.goal_prefill_info);
        binding.goalsRoot.post(() -> binding.goalsRoot.smoothScrollTo(0, card.getRoot().getTop()));
    }

    @Override protected void onSaveInstanceState(@NonNull Bundle outState) {
        if (proposal != null && proposalIndex >= 0 && UserDatabase.ownsProfile(auth, uid)) {
            ViewStepwiseGoalBinding card = "weekly".equals(proposal.period)
                    ? weeklyCards[proposalIndex] : cards[proposalIndex];
            outState.putString(PROPOSAL_INPUT, card.goalInput.getText().toString());
        }
        super.onSaveInstanceState(outState);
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
        binding.goalsStatus.setText(saveState.uncertain ? R.string.goals_unconfirmed : R.string.nav_goals);
        binding.goalsRetry.setVisibility(View.GONE);
        for (int i = 0; i < cards.length; i++) renderCard(i, day);
        PeriodSummary week = summaryProgress(day, PeriodSummary.Period.WEEK);
        for (int i = 0; i < weeklyCards.length; i++) renderWeeklyCard(i, day, week);
        renderProposal(day);
        setEnabled(true);
        handler.removeCallbacksAndMessages(null);
        long next = day.plusDays(1).atStartOfDay(GoalHistory.ZONE).toInstant().toEpochMilli();
        handler.postDelayed(this::render, Math.max(1000, next - (System.currentTimeMillis() + offset)));
    }

    private void renderProposal(LocalDate day) {
        if (proposal == null || proposalIndex < 0) return;
        String timing;
        if ("weekly".equals(proposal.period)) {
            boolean validWeekly = isWeeklyNodeValid(
                    data.child("goals").child("weekly_" + proposal.metric), proposal.metric, day);
            timing = validWeekly ? getString(R.string.goal_prefill_week_today, day)
                    : getString(R.string.goal_prefill_unknown);
        } else {
            DataSnapshot node = data.child("goals").child("daily_" + proposal.metric);
            if (node.exists() && !node.child("history").exists()) {
                timing = getString(R.string.goal_prefill_unknown);
            } else {
                GoalHistory.Entry current = history(node).at(day);
                timing = getString(R.string.goal_prefill_daily_today, day);
            }
        }
        binding.goalProposalInfo.setText(getString(R.string.goal_prefill_info) + "\n" + timing);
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
                    ? "" : format(index, current.target));
        }
        card.goalCurrent.setVisibility(card.goalCurrent.getText().length() == 0 ? View.GONE : View.VISIBLE);
        card.goalPending.setVisibility(next == null ? View.GONE : View.VISIBLE);
        if (next != null) card.goalPending.setText(next.active
                ? getString(R.string.goal_pending, day.plusDays(1), format(index, next.target))
                : getString(R.string.goal_pending_delete, day.plusDays(1)));
        card.goalDelete.setVisibility(!legacy && current != null && current.active ? View.VISIBLE : View.GONE);
        card.goalCancelPending.setVisibility(!legacy && next != null ? View.VISIBLE : View.GONE);
        card.goalInputLayout.setEnabled(!legacy);
        card.goalSave.setEnabled(!legacy);
        if (index == 0 && current == null && card.goalInput.getText().length() == 0) {
            double total = 0;
            int days = 0;
            for (int i = 1; i <= 7; i++) {
                Number steps = number(data.child("steps").child(day.minusDays(i).toString())
                        .child("stepCount").getValue());
                if (steps != null && steps.longValue() > 0) {
                    total += steps.doubleValue();
                    days++;
                }
            }
            if (days >= ReviewLogic.MIN_DAYS) {
                long target = Math.round(total / days * 1.1 / 100) * 100;
                card.goalInput.setText(String.valueOf(Math.max(1000, Math.min(target, 12000))));
            } else {
                String level = data.child("profile").child("activityLevel").getValue(String.class);
                if ("low".equals(level)) card.goalInput.setText("5000");
                if ("moderate".equals(level)) card.goalInput.setText("7000");
                if ("high".equals(level)) card.goalInput.setText("9000");
            }
        }
        card.goalProgress.setText(progress(index, day));
        card.goalProgress.setVisibility(card.goalProgress.getText().length() == 0 ? View.GONE : View.VISIBLE);
    }

    private String progress(int index, LocalDate day) {
        if (index == 0) {
            Number value = number(data.child("steps").child(day.toString()).child("stepCount").getValue());
            return value == null || value.longValue() < 0 ? ""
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
                    : "";
        }
        PeriodSummary.Metric distance = summaryProgress(day, PeriodSummary.Period.DAY).distance;
        return distance.value != null ? format(index, distance.value) + "\n" + getString(R.string.goal_distance_partial)
                : "";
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

    private static Double optionalNumber(DataSnapshot node) {
        Number value = number(node.getValue());
        return value == null || !Double.isFinite(value.doubleValue()) ? null : value.doubleValue();
    }

    private PeriodSummary summaryProgress(LocalDate day, PeriodSummary.Period period) {
        Map<LocalDate, Double> steps = new HashMap<>();
        PeriodSummary.Range range = new PeriodSummary.Range(day, period);
        for (LocalDate date = range.start; date.isBefore(range.end) && !date.isAfter(day);
             date = date.plusDays(1)) {
            Double count = optionalNumber(data.child("steps").child(date.toString()).child("stepCount"));
            if (count != null) steps.put(date, count);
        }
        List<PeriodSummary.Run> runs = new ArrayList<>();
        for (DataSnapshot run : data.child("runs").getChildren()) {
            Number start = number(run.child("startedAt").getValue());
            Long millis = start != null && Double.isFinite(start.doubleValue())
                    && start.doubleValue() >= 0 ? start.longValue() : null;
            if (millis != null && Instant.ofEpochMilli(millis).atZone(GoalHistory.ZONE)
                    .toLocalDate().isAfter(day)) continue;
            runs.add(new PeriodSummary.Run(run.getKey(), run.child("status").getValue(String.class),
                    millis, optionalNumber(run.child("activeSeconds")),
                    optionalNumber(run.child("distanceMeters")), optionalNumber(run.child("estimatedCalories")),
                    optionalNumber(run.child("stepCount"))));
        }
        return PeriodSummary.calculate(range, runs, steps, PeriodSummary.Source.READY,
                PeriodSummary.Source.READY, null, false);
    }

    private static WeeklyGoalHistory weeklyHistory(DataSnapshot node, String metric, LocalDate day) {
        Map<LocalDate, GoalHistory.Entry> entries = new HashMap<>();
        if (!node.exists()) return new WeeklyGoalHistory(entries);
        if (!("weekly_" + metric).equals(node.child("goalId").getValue(String.class))
                || !metric.equals(node.child("metric").getValue(String.class))
                || !"weekly".equals(node.child("period").getValue(String.class))
                || !node.child("history").exists()) throw new IllegalArgumentException("Invalid weekly goal");
        for (DataSnapshot item : node.child("history").getChildren()) {
            LocalDate date = LocalDate.parse(item.getKey());
            if (date.isAfter(day)) throw new IllegalArgumentException("Future weekly history");
            String state = item.child("state").getValue(String.class);
            Number target = number(item.child("targetValue").getValue());
            if ("deleted".equals(state)) entries.put(date, new GoalHistory.Entry(false, 0));
            else if ("active".equals(state) && target != null)
                entries.put(date, new GoalHistory.Entry(true, target.doubleValue()));
            else throw new IllegalArgumentException("Invalid weekly history");
        }
        return new WeeklyGoalHistory(entries);
    }

    private static boolean isWeeklyNodeValid(DataSnapshot node, String metric, LocalDate day) {
        if (day == null) return false;
        try { weeklyHistory(node, metric, day); return true; }
        catch (RuntimeException error) { return false; }
    }

    private void renderWeeklyCard(int index, LocalDate day, PeriodSummary progress) {
        ViewStepwiseGoalBinding card = weeklyCards[index];
        try {
            WeeklyGoalHistory history = weeklyHistory(
                    data.child("goals").child("weekly_" + METRICS[index]), METRICS[index], day);
            GoalHistory.Entry current = history.at(day);
            card.goalCurrent.setText(current == null || !current.active
                    ? ""
                    : getString(R.string.weekly_goal_current, format(index, current.target)));
            card.goalCurrent.setVisibility(card.goalCurrent.getText().length() == 0 ? View.GONE : View.VISIBLE);
            card.goalDelete.setVisibility(current != null && current.active ? View.VISIBLE : View.GONE);
            PeriodSummary.Metric metric = index == 0 ? progress.steps
                    : index == 1 ? progress.distance : progress.calories;
            if (metric.quality == PeriodSummary.Quality.ERROR) {
                card.goalProgress.setText(R.string.summary_source_error);
                card.goalProgress.setVisibility(View.VISIBLE);
            } else if (metric.quality == PeriodSummary.Quality.LOADING) {
                card.goalProgress.setText(R.string.history_loading);
                card.goalProgress.setVisibility(View.VISIBLE);
            } else {
                card.goalProgress.setText(metric.value == null ? ""
                        : getString(R.string.weekly_goal_known_progress, format(index, metric.value)));
                card.goalProgress.setVisibility(metric.value == null ? View.GONE : View.VISIBLE);
            }
        } catch (RuntimeException error) {
            card.goalCurrent.setText(R.string.weekly_goal_bad_data);
            card.goalCurrent.setVisibility(View.VISIBLE);
            card.goalProgress.setText("");
            card.goalProgress.setVisibility(View.GONE);
            card.goalDelete.setVisibility(View.GONE);
        }
    }

    private void saveWeekly(int index) {
        String raw = weeklyCards[index].goalInput.getText().toString().trim();
        char decimal = DecimalFormatSymbols.getInstance().getDecimalSeparator();
        String separator = java.util.regex.Pattern.quote(String.valueOf(decimal));
        if (!raw.matches(index == 0 ? "[0-9]+" : "[0-9]+(" + separator + "[0-9]+)?")) {
            weeklyCards[index].goalInputLayout.setError(getString(R.string.goal_invalid));
            return;
        }
        try {
            double value = Double.parseDouble(raw.replace(decimal, '.'));
            if (index == 1) value = Units.toMeters(value, Units.isMile(this));
            if (!Double.isFinite(value) || value <= 0) throw new NumberFormatException();
            weeklyCards[index].goalInputLayout.setError(null);
            mutateWeekly(index, true, value);
        } catch (NumberFormatException error) {
            weeklyCards[index].goalInputLayout.setError(getString(R.string.goal_invalid));
        }
    }

    private void mutateWeekly(int index, boolean active, double target) {
        LocalDate requestDay = today();
        if (!valid() || saveState.pending || requestDay == null || !requestDay.equals(displayedDay)) {
            binding.goalsStatus.setText(R.string.goals_stale);
            return;
        }
        saveState.pending = true;
        saveState.uncertain = false;
        render();
        String metric = METRICS[index];
        String id = "weekly_" + metric;
        root.child("goals").child(id).runTransaction(new Transaction.Handler() {
            @NonNull @Override public Transaction.Result doTransaction(@NonNull MutableData current) {
                if (!UserDatabase.ownsProfile(auth, uid) || !requestDay.equals(today()))
                    return Transaction.abort();
                Map<LocalDate, GoalHistory.Entry> entries = new HashMap<>();
                try {
                    if (current.getValue() != null) {
                        if (!id.equals(current.child("goalId").getValue(String.class))
                                || !metric.equals(current.child("metric").getValue(String.class))
                                || !"weekly".equals(current.child("period").getValue(String.class))
                                || current.child("history").getValue() == null) return Transaction.abort();
                        for (MutableData item : current.child("history").getChildren()) {
                            LocalDate date = LocalDate.parse(item.getKey());
                            if (date.isAfter(requestDay)) return Transaction.abort();
                            String state = item.child("state").getValue(String.class);
                            Number old = number(item.child("targetValue").getValue());
                            if ("deleted".equals(state)) entries.put(date, new GoalHistory.Entry(false, 0));
                            else if ("active".equals(state) && old != null)
                                entries.put(date, new GoalHistory.Entry(true, old.doubleValue()));
                            else return Transaction.abort();
                        }
                    }
                    WeeklyGoalHistory history = new WeeklyGoalHistory(entries);
                    if (active) history.set(requestDay, target);
                    else history.delete(requestDay);
                    if (current.getValue() == null) {
                        current.child("goalId").setValue(id);
                        current.child("metric").setValue(metric);
                        current.child("period").setValue("weekly");
                    }
                    MutableData entry = current.child("history").child(requestDay.toString());
                    entry.child("state").setValue(active ? "active" : "deleted");
                    entry.child("targetValue").setValue(active ? target : null);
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
            boolean validWeekly = data != null && isWeeklyNodeValid(
                    data.child("goals").child("weekly_" + METRICS[i]), METRICS[i], displayedDay);
            weeklyCards[i].goalInputLayout.setEnabled(enabled && validWeekly);
            weeklyCards[i].goalSave.setEnabled(enabled && validWeekly);
            weeklyCards[i].goalDelete.setEnabled(enabled && validWeekly);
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
        Object expectedPending = data == null ? null : data.child("goals")
                .child("daily_" + METRICS[index]).child("history")
                .child(requestDay.plusDays(1).toString()).getValue();
        render();
        String metric = METRICS[index];
        root.child("goals").child("daily_" + metric).runTransaction(new Transaction.Handler() {
            @NonNull @Override public Transaction.Result doTransaction(@NonNull MutableData current) {
                if (!UserDatabase.ownsProfile(auth, uid) || !requestDay.equals(today())) return Transaction.abort();
                if (!java.util.Objects.equals(expectedPending,
                        current.child("history").child(requestDay.plusDays(1).toString()).getValue()))
                    return Transaction.abort();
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
                    LocalDate changedDay = "cancel".equals(action) ? requestDay.plusDays(1) : requestDay;
                    GoalHistory.Entry changed = values.snapshot().get(changedDay);
                    MutableData entry = current.child("history").child(changedDay.toString());
                    if (changed == null) entry.setValue(null);
                    else {
                        entry.child("state").setValue(changed.active ? "active" : "deleted");
                        entry.child("targetValue").setValue(changed.active ? changed.target : null);
                    }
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

