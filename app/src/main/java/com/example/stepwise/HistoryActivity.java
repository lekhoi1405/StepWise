package com.example.stepwise;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.stepwise.databinding.ActivityHistoryBinding;
import com.example.stepwise.databinding.ViewStepwiseHistoryItemBinding;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Locale;

public final class HistoryActivity extends AppCompatActivity {
    private static final long READ_TIMEOUT_MS = 10_000;
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private ActivityHistoryBinding binding;
    private FirebaseAuth auth;
    private String uid;
    private boolean started;
    private DatabaseReference runs;
    private ValueEventListener listener;
    private DatabaseReference steps;
    private ValueEventListener stepsListener;
    private LocalDate from, to;

    private String pendingCsv;
    private Double strideMeters;
    private final androidx.activity.result.ActivityResultLauncher<String> exportLauncher =
            registerForActivityResult(
                    new androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/csv"),
                    this::writeCsv);
    private final Runnable stepsTimeout = () -> {
        if (valid() && this.stepSource == PeriodSummary.Source.LOADING) {
            detachSteps();
            stepSource = PeriodSummary.Source.ERROR;
            renderSummary();
        }
    };
    private String selectedRunId;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<DataSnapshot> items = new ArrayList<>();
    private final List<DataSnapshot> allRuns = new ArrayList<>();
    private final Map<LocalDate, Double> daySteps = new HashMap<>();
    private PeriodSummary.Source runSource = PeriodSummary.Source.LOADING;
    private PeriodSummary.Source stepSource = PeriodSummary.Source.LOADING;
    private PeriodSummary.Period period = PeriodSummary.Period.DAY;
    private LocalDate selectedDay = LocalDate.now(ZONE);
    private final RunAdapter adapter = new RunAdapter();
    private final FirebaseAuth.AuthStateListener authListener = session -> {
        FirebaseUser current = session.getCurrentUser();
        if (started && (current == null || !current.getUid().equals(uid))) {
            clear();
            finish();
        }
    };
    private final Runnable timeout = () -> showError();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        binding = ActivityHistoryBinding.inflate(getLayoutInflater());
        binding.getRoot().setVisibility(View.INVISIBLE);
        setContentView(binding.getRoot());
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (view, insets) -> {
            Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return insets;
        });
        auth = FirebaseAuth.getInstance();
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            finish();
            return;
        }
        uid = user.getUid();
        MainNavigation.setup(this, findViewById(R.id.bottom_navigation), R.id.nav_history, false, null);
        if (savedInstanceState != null && uid.equals(savedInstanceState.getString("owner"))) {
            selectedRunId = savedInstanceState.getString("selectedRun");
            try {
                selectedDay = LocalDate.parse(savedInstanceState.getString("summaryDay"));
                period = PeriodSummary.Period.valueOf(savedInstanceState.getString("summaryPeriod"));
            } catch (RuntimeException ignored) {
                selectedDay = LocalDate.now(ZONE);
                period = PeriodSummary.Period.DAY;
            }
        }
        binding.historyList.setLayoutManager(new LinearLayoutManager(this));
        binding.historyList.setAdapter(adapter);
        binding.historyToolbar.setNavigationOnClickListener(v -> back());
        binding.historyRetry.setOnClickListener(v -> load());
        binding.historySummary.summaryPeriod.check(period == PeriodSummary.Period.WEEK
                ? R.id.summary_week : period == PeriodSummary.Period.MONTH
                ? R.id.summary_month : R.id.summary_day);
        binding.historySummary.summaryPeriod.addOnButtonCheckedListener((group, id, checked) -> {
            if (!checked) return;
            from = null;
            period = id == R.id.summary_week ? PeriodSummary.Period.WEEK
                    : id == R.id.summary_month ? PeriodSummary.Period.MONTH : PeriodSummary.Period.DAY;
            renderPeriod();
        });
        binding.historySummary.summaryPrevious.setOnClickListener(v -> movePeriod(-1));
        binding.historySummary.summaryNext.setOnClickListener(v -> movePeriod(1));
        binding.historySummary.summaryRetry.setOnClickListener(v -> {
            if (runSource == PeriodSummary.Source.ERROR) load();
            if (stepSource == PeriodSummary.Source.ERROR) loadSteps();
        });
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                back();
            }
        });
        binding.historySummary.summaryExport.setOnClickListener(v -> {
            StringBuilder csv = new StringBuilder(
                    "ngay_gio,thoi_gian_giay,quang_duong_met,so_buoc,calo_kcal\n");
            for (DataSnapshot run : items) {
                csv.append(date(run)).append(',')
                        .append(csvNumber(run, "activeSeconds")).append(',')
                        .append(csvNumber(run, "distanceMeters")).append(',')
                        .append(csvNumber(run, "stepCount")).append(',')
                        .append(csvNumber(run, "estimatedCalories")).append('\n');
            }
            pendingCsv = csv.toString(); // giữ lại vì danh sách bị xóa khi mở màn chọn nơi lưu
            exportLauncher.launch("stepwise.csv");
        });
        binding.historySummary.summaryFilter.setOnClickListener(v -> {
            com.google.android.material.datepicker.MaterialDatePicker<androidx.core.util.Pair<Long, Long>> picker =
                    com.google.android.material.datepicker.MaterialDatePicker.Builder.dateRangePicker().build();
            picker.addOnPositiveButtonClickListener(range -> {
                from = Instant.ofEpochMilli(range.first).atZone(java.time.ZoneOffset.UTC).toLocalDate();
                to = Instant.ofEpochMilli(range.second).atZone(java.time.ZoneOffset.UTC).toLocalDate();
                renderPeriod();
            });
            picker.show(getSupportFragmentManager(), "range");
        });
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        if (UserDatabase.ownsProfile(auth, uid)) {
            out.putString("owner", uid);
            out.putString("selectedRun", selectedRunId);
            out.putString("summaryDay", selectedDay.toString());
            out.putString("summaryPeriod", period.name());
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (!UserDatabase.ownsProfile(auth, uid)) {
            finish();
            return;
        }
        started = true;
        auth.addAuthStateListener(authListener);
        runs = UserDatabase.userRoot(auth, uid).child("runs");
        steps = UserDatabase.userRoot(auth, uid).child("steps");
        load();
        loadSteps();
        UserDatabase.userRoot(auth, uid).child("profile").get().addOnSuccessListener(p -> {
            if (!valid()) return;
            strideMeters = ProfileInput.effectiveStrideMeters(p);
            renderSummary();
        });
    }

    @Override
    protected void onStop() {
        started = false;
        detach();
        detachSteps();
        clear();
        if (auth != null) auth.removeAuthStateListener(authListener);
        super.onStop();
    }

    private boolean valid() {
        return started && UserDatabase.ownsProfile(auth, uid);
    }

    private void load() {
        if (!valid()) return;
        detach();
        runSource = PeriodSummary.Source.LOADING;
        allRuns.clear();
        renderPeriod();
        items.clear();
        adapter.notifyDataSetChanged();
        binding.historyDetailText.setText(null);
        binding.historyList.setVisibility(View.VISIBLE);
        binding.summaryScroll.setVisibility(View.VISIBLE);
        binding.historyDetailScroll.setVisibility(View.GONE);
        binding.historyToolbar.setTitle(R.string.history_title);
        binding.historyProgress.setVisibility(View.VISIBLE);
        binding.historyStatus.setText(R.string.history_loading);
        binding.historyStatus.setVisibility(View.VISIBLE);
        binding.historyRetry.setVisibility(View.GONE);
        binding.getRoot().setVisibility(View.VISIBLE);
        ValueEventListener request = new ValueEventListener() {
            @Override public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!valid() || listener != this) return;
                handler.removeCallbacks(timeout);
                allRuns.clear();
                for (DataSnapshot run : snapshot.getChildren()) {
                    if ("finished".equals(run.child("status").getValue())) allRuns.add(run);
                }
                runSource = PeriodSummary.Source.READY;
                renderPeriod();
                binding.historyProgress.setVisibility(View.GONE);
                binding.historyRetry.setVisibility(View.GONE);
                binding.historyStatus.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
                if (items.isEmpty()) binding.historyStatus.setText(R.string.history_empty);
                if (selectedRunId != null) {
                    DataSnapshot selected = findSelected();
                    if (selected != null) showDetail(selected);
                    else selectedRunId = null;
                }
            }

            @Override public void onCancelled(@NonNull DatabaseError error) {
                if (valid() && listener == this) showError();
            }
        };
        listener = request;
        runs.addValueEventListener(request);
        handler.postDelayed(timeout, READ_TIMEOUT_MS);
    }

    private void loadSteps() {
        if (!valid()) return;
        detachSteps();
        daySteps.clear();
        stepSource = PeriodSummary.Source.LOADING;
        renderSummary();
        ValueEventListener request = new ValueEventListener() {
            @Override public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!valid() || stepsListener != this) return;
                handler.removeCallbacks(stepsTimeout);
                daySteps.clear();
                for (DataSnapshot item : snapshot.getChildren()) {
                    try {
                        LocalDate day = LocalDate.parse(item.getKey());
                        double count = number(item, "stepCount");
                        if (Double.isFinite(count) && count == Math.floor(count)) daySteps.put(day, count);
                    } catch (RuntimeException ignored) {
                        // An invalid date key cannot be assigned to a period.
                    }
                }
                stepSource = PeriodSummary.Source.READY;
                renderSummary();
            }

            @Override public void onCancelled(@NonNull DatabaseError error) {
                if (valid() && stepsListener == this) {
                    detachSteps();
                    daySteps.clear();
                    stepSource = PeriodSummary.Source.ERROR;
                    renderSummary();
                }
            }
        };
        stepsListener = request;
        steps.addValueEventListener(request);
        handler.postDelayed(stepsTimeout, READ_TIMEOUT_MS);
    }

    private void detachSteps() {
        handler.removeCallbacks(stepsTimeout);
        if (steps != null && stepsListener != null) steps.removeEventListener(stepsListener);
        stepsListener = null;
    }

    private void movePeriod(int direction) {
        from = null;
        if (period == PeriodSummary.Period.WEEK) selectedDay = selectedDay.plusWeeks(direction);
        else if (period == PeriodSummary.Period.MONTH) selectedDay = selectedDay.plusMonths(direction);
        else selectedDay = selectedDay.plusDays(direction);
        renderPeriod();
    }

    private void renderPeriod() {
        if (!valid()) return;
        PeriodSummary.Range range = new PeriodSummary.Range(selectedDay, period);
        items.clear();
        for (DataSnapshot run : allRuns) {
            long start = startTime(run);
            if (start == Long.MIN_VALUE) {
                // Keep older records visible when their date cannot be assigned.
                items.add(run);
                continue;
            }
            try {
                LocalDate day = Instant.ofEpochMilli(start).atZone(ZONE).toLocalDate();
                if (from == null ? range.contains(day)
                        : !day.isBefore(from) && !day.isAfter(to)) items.add(run);
            } catch (RuntimeException ignored) {
                items.add(run);
            }
        }
        items.sort(Comparator.comparingLong(HistoryActivity::startTime).reversed()
                .thenComparing(run -> run.getKey() == null ? "" : run.getKey()));
        adapter.notifyDataSetChanged();
        if (runSource == PeriodSummary.Source.READY && selectedRunId == null) {
            binding.historyStatus.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
            if (items.isEmpty()) binding.historyStatus.setText(R.string.history_empty);
        }
        DateTimeFormatter format = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.getDefault());
        String first = format.format(range.start);
        String last = format.format(range.end.minusDays(1));
        binding.historySummary.summaryRange.setText(range.start.plusDays(1).equals(range.end)
                ? first : getString(R.string.summary_between, first, last));
        if (from != null) binding.historySummary.summaryRange.setText(
                getString(R.string.summary_between, format.format(from), format.format(to)));
        renderSummary();
    }

    private void renderSummary() {
        if (!valid()) return;
        List<PeriodSummary.Run> inputs = new ArrayList<>();
        for (DataSnapshot run : allRuns) {
            long start = startTime(run);
            inputs.add(new PeriodSummary.Run(run.getKey(), "finished",
                    start == Long.MIN_VALUE ? null : start,
                    optionalNumber(run, "activeSeconds"), optionalNumber(run, "distanceMeters"),
                    optionalNumber(run, "estimatedCalories"), optionalNumber(run, "stepCount")));
        }
        PeriodSummary result = PeriodSummary.calculate(new PeriodSummary.Range(selectedDay, period),
                inputs, daySteps, runSource, stepSource, strideMeters, strideMeters != null);
        StringBuilder summary = new StringBuilder();
        summaryLine(summary, R.string.summary_runs, result.runs, 0);
        summaryLine(summary, R.string.history_duration, result.duration, 1);
        summaryLine(summary, R.string.summary_steps, result.steps, 2);
        summaryLine(summary, R.string.history_distance, result.distance, 3);
        summaryLine(summary, R.string.summary_calories, result.calories, 4);
        binding.historySummary.summaryMetrics.setText(summary.toString().trim());
        binding.historySummary.summaryRetry.setVisibility(
                runSource == PeriodSummary.Source.ERROR || stepSource == PeriodSummary.Source.ERROR
                        ? View.VISIBLE : View.GONE);
        renderChart();
        binding.historySummary.summaryMetrics.setVisibility(from != null ? View.GONE : View.VISIBLE);
        if (from != null) binding.historySummary.summaryChartCard.setVisibility(View.GONE);
    }

    private void renderChart() {
        if (period == PeriodSummary.Period.DAY || stepSource != PeriodSummary.Source.READY) {
            binding.historySummary.summaryChartCard.setVisibility(View.GONE);
            return;
        }
        PeriodSummary.Range range = new PeriodSummary.Range(selectedDay, period);
        List<Double> values = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        double max = -1;
        for (LocalDate day = range.start; day.isBefore(range.end); day = day.plusDays(1)) {
            Double value = daySteps.get(day);
            values.add(value);
            labels.add(String.valueOf(day.getDayOfMonth()));
            if (value != null && value > max) {
                max = value;
            }
        }
        binding.historySummary.summaryChart.setData(
                values.toArray(new Double[0]), labels.toArray(new String[0]));
        binding.historySummary.summaryChartCaption.setText(max < 0
                ? getString(R.string.chart_empty)
                : getString(R.string.chart_max, String.format(Locale.getDefault(), "%.0f", max)));
        binding.historySummary.summaryChartCard.setVisibility(View.VISIBLE);
    }

    private static Double optionalNumber(DataSnapshot snapshot, String key) {
        double value = number(snapshot, key);
        return Double.isNaN(value) ? null : value;
    }

    private void summaryLine(StringBuilder out, int title, PeriodSummary.Metric metric, int type) {
        String value;
        if (metric.quality == PeriodSummary.Quality.ERROR) {
            value = getString(R.string.summary_source_error);
        } else if (metric.quality == PeriodSummary.Quality.LOADING) {
            value = getString(R.string.history_loading);
        } else if (metric.value == null) {
            value = getString(R.string.history_unavailable);
        } else {
            double n = metric.value;
            if (type == 1) {
                long seconds = (long) n;
                value = String.format(Locale.getDefault(), "%d:%02d:%02d", seconds / 3600,
                        (seconds % 3600) / 60, seconds % 60);
            } else if (type == 2) {
                value = getString(R.string.summary_steps_value, String.format(Locale.getDefault(), "%.0f", n));
            } else if (type == 3) {
                value = Units.distance(n, Units.isMile(this));
            } else if (type == 4) {
                value = getString(R.string.summary_calories_value, String.format(Locale.getDefault(), "%.2f", n));
            } else {
                value = String.format(Locale.getDefault(), "%.0f", n);
            }
            if (metric.quality == PeriodSummary.Quality.PARTIAL) {
                value = getString(R.string.summary_partial, value);
            }
        }
        out.append(getString(R.string.history_metric, getString(title), value)).append("\n");
    }

    private void showError() {
        if (!valid()) return;
        detach();
        allRuns.clear();
        runSource = PeriodSummary.Source.ERROR;
        renderSummary();
        items.clear();
        adapter.notifyDataSetChanged();
        binding.historyDetailText.setText(null);
        selectedRunId = null;
        binding.historyDetailScroll.setVisibility(View.GONE);
        binding.historyList.setVisibility(View.VISIBLE);
        binding.summaryScroll.setVisibility(View.VISIBLE);
        binding.historyToolbar.setTitle(R.string.history_title);
        binding.historyProgress.setVisibility(View.GONE);
        binding.historyStatus.setText(R.string.history_error);
        binding.historyStatus.setVisibility(View.VISIBLE);
        binding.historyRetry.setVisibility(View.VISIBLE);
        binding.getRoot().setVisibility(View.VISIBLE);
    }

    private void detach() {
        handler.removeCallbacks(timeout);
        if (runs != null && listener != null) runs.removeEventListener(listener);
        listener = null;
    }

    private void clear() {
        items.clear();
        allRuns.clear();
        daySteps.clear();
        runSource = PeriodSummary.Source.LOADING;
        stepSource = PeriodSummary.Source.LOADING;
        adapter.notifyDataSetChanged();
        if (binding != null) {
            binding.historyDetailText.setText(null);
            binding.historySummary.summaryMetrics.setText(null);
            binding.getRoot().setVisibility(View.INVISIBLE);
        }
    }

    private DataSnapshot findSelected() {
        for (DataSnapshot item : items) {
            if (selectedRunId.equals(item.getKey())) return item;
        }
        return null;
    }

    private void showDetail(DataSnapshot run) {
        if (!valid()) return;
        selectedRunId = run.getKey();
        binding.historyToolbar.setTitle(R.string.history_detail);
        binding.historyList.setVisibility(View.GONE);
        binding.summaryScroll.setVisibility(View.GONE);
        binding.historyStatus.setVisibility(View.GONE);
        binding.historyDetailScroll.setVisibility(View.VISIBLE);
        List<double[]> route = new ArrayList<>();
        for (DataSnapshot point : run.child("route").getChildren()) {
            Object lat = point.child("lat").getValue();
            Object lng = point.child("lng").getValue();
            if (lat instanceof Number && lng instanceof Number) {
                route.add(new double[]{((Number) lat).doubleValue(), ((Number) lng).doubleValue()});
            }
        }
        binding.historyRoute.setRoute(route);
        binding.historyRouteNote.setText(route.size() >= 2 ? "" : getString(R.string.history_no_route));
        StringBuilder text = new StringBuilder();
        append(text, R.string.history_time, date(run));
        append(text, R.string.history_duration, duration(run, "activeSeconds"));
        append(text, R.string.history_distance, distance(run));
        append(text, R.string.history_pace, pace(run, "distanceMeters", "activeSeconds"));
        append(text, R.string.history_run_pace, pace(run, "runningMeters", "runningSeconds"));
        append(text, R.string.history_cadence, cadence(run));
        append(text, R.string.history_still, duration(run, "standingSeconds"));
        append(text, R.string.history_walk, duration(run, "walkingSeconds"));
        append(text, R.string.history_run, duration(run, "runningSeconds"));
        binding.historyDetailText.setText(text.toString().trim());
        // Nút chia sẻ, không gửi tọa độ hay đường chạy
        binding.historyShare.setOnClickListener(v -> {
            String shareText = "Buổi chạy với StepWise\n"
                    + "Ngày: " + date(run) + "\n"
                    + "Thời gian: " + duration(run, "activeSeconds") + "\n"
                    + "Quãng đường: " + distance(run) + "\n"
                    + "Pace: " + pace(run, "distanceMeters", "activeSeconds");
            android.content.Intent send = new android.content.Intent(android.content.Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(android.content.Intent.EXTRA_TEXT, shareText);
            startActivity(android.content.Intent.createChooser(send, getString(R.string.history_share)));
        });
        String id = run.getKey();

// Nút xóa buổi chạy
        binding.historyDelete.setOnClickListener(v ->
                new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                        .setMessage(R.string.history_delete_confirm)
                        .setPositiveButton(android.R.string.ok, (d, w) -> {
                            back();
                            runs.child(id).removeValue();
                        })
                        .setNegativeButton(android.R.string.cancel, null)
                        .show());

// Nút sửa quãng đường
        binding.historyEdit.setOnClickListener(v -> {
            boolean mile = Units.isMile(this);
            android.widget.EditText input = new android.widget.EditText(this);
            input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                    | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
            input.setHint(Units.label(mile));
            new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                    .setTitle(getString(R.string.history_edit) + " (" + Units.label(mile) + ")")
                    .setView(input)
                    .setPositiveButton(android.R.string.ok, (d, w) -> {
                        try {
                            double entered = Double.parseDouble(
                                    input.getText().toString().trim().replace(',', '.'));
                            double meters = Units.toMeters(entered, mile);
                            if (Double.isFinite(meters) && meters > 0 && meters < 1_000_000) {
                                runs.child(id).child("distanceMeters").setValue(meters);
                            }
                        } catch (NumberFormatException ignored) {
                            // nhập sai thì không sửa
                        }
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
        });
    }

    private void append(StringBuilder text, int label, String value) {
        text.append(getString(R.string.history_metric, getString(label), value)).append("\n\n");
    }

    private static String csvNumber(DataSnapshot run, String key) {
        double value = number(run, key);
        return Double.isNaN(value) ? "" : String.valueOf(value); // thiếu dữ liệu thì để trống
    }

    private void writeCsv(android.net.Uri uri) {
        if (uri == null || pendingCsv == null) return;
        try (java.io.OutputStream out = getContentResolver().openOutputStream(uri)) {
            out.write(("\uFEFF" + pendingCsv).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            android.widget.Toast.makeText(this, R.string.history_export_done,
                    android.widget.Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            android.widget.Toast.makeText(this, R.string.history_export_failed,
                    android.widget.Toast.LENGTH_SHORT).show();
        }
        pendingCsv = null;
    }

    private void back() {
        if (selectedRunId != null) {
            selectedRunId = null;
            binding.historyDetailText.setText(null);
            binding.historyDetailScroll.setVisibility(View.GONE);
            binding.historyToolbar.setTitle(R.string.history_title);
            binding.historyList.setVisibility(View.VISIBLE);
            binding.summaryScroll.setVisibility(View.VISIBLE);
            binding.historyStatus.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
        } else {
            finish();
        }
    }

    private static double number(DataSnapshot run, String key) {
        Object raw = run.child(key).getValue();
        if (!(raw instanceof Number)) return Double.NaN;
        double value = ((Number) raw).doubleValue();
        return Double.isFinite(value) && value >= 0 ? value : Double.NaN;
    }

    private static long startTime(DataSnapshot run) {
        double value = number(run, "startedAt");
        return Double.isNaN(value) || value > Long.MAX_VALUE || value != Math.floor(value)
                ? Long.MIN_VALUE : (long) value;
    }

    private String date(DataSnapshot run) {
        long time = startTime(run);
        if (time == Long.MIN_VALUE) return getString(R.string.history_unavailable);
        try {
            return DateTimeFormatter.ofPattern("dd/MM/yyyy · HH:mm", Locale.getDefault())
                    .format(Instant.ofEpochMilli(time).atZone(ZONE));
        } catch (RuntimeException error) {
            return getString(R.string.history_unavailable);
        }
    }

    private String duration(DataSnapshot run, String key) {
        double value = number(run, key);
        if (Double.isNaN(value) || value > Long.MAX_VALUE || value != Math.floor(value))
            return getString(R.string.history_unavailable);
        long seconds = (long) value;
        return String.format(Locale.getDefault(), "%d:%02d:%02d", seconds / 3600,
                (seconds % 3600) / 60, seconds % 60);
    }

    private String distance(DataSnapshot run) {
        double meters = number(run, "distanceMeters");
        return Double.isNaN(meters) ? getString(R.string.history_unavailable)
                : Units.distance(meters, Units.isMile(this));
    }

    private String pace(DataSnapshot run, String metersKey, String secondsKey) {
        double meters = number(run, metersKey);
        double seconds = number(run, secondsKey);
        if (Double.isNaN(meters) || Double.isNaN(seconds) || meters <= 0 || seconds <= 0
                || seconds != Math.floor(seconds))
            return getString(R.string.history_unavailable);
        boolean mile = Units.isMile(this);
        double paceSeconds = Units.paceSeconds(seconds * 1000 / meters, mile);
        if (!Double.isFinite(paceSeconds) || paceSeconds > Long.MAX_VALUE)
            return getString(R.string.history_unavailable);
        long rounded = Math.round(paceSeconds);
        return String.format(Locale.getDefault(), "%d:%02d %s", rounded / 60, rounded % 60,
                Units.paceUnit(mile));
    }

    private String cadence(DataSnapshot run) {
        double cadence = number(run, "averageCadence");
        return Double.isNaN(cadence) ? getString(R.string.history_unavailable)
                : getString(R.string.history_value_cadence, String.format(Locale.getDefault(), "%.0f", cadence));
    }

    private final class RunAdapter extends RecyclerView.Adapter<RunHolder> {
        @NonNull @Override public RunHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            return new RunHolder(ViewStepwiseHistoryItemBinding.inflate(LayoutInflater.from(parent.getContext()),
                    parent, false));
        }

        @Override public void onBindViewHolder(@NonNull RunHolder holder, int position) {
            DataSnapshot item = items.get(position);
            holder.binding.runDate.setText(date(item));
            holder.binding.runSummary.setText(getString(R.string.history_metric,
                    getString(R.string.history_duration), duration(item, "activeSeconds"))
                    + "\n" + getString(R.string.history_metric, getString(R.string.history_distance), distance(item)));
            holder.binding.getRoot().setOnClickListener(v -> {
                if (valid()) showDetail(item);
            });
        }

        @Override public int getItemCount() {
            return items.size();
        }
    }

    private static final class RunHolder extends RecyclerView.ViewHolder {
        final ViewStepwiseHistoryItemBinding binding;

        RunHolder(ViewStepwiseHistoryItemBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}

