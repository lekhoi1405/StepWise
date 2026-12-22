package com.example.stepwise;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Tính quãng đường, pace và nhịp bước của một buổi chạy. Không dùng Android. */
final class RunMetrics {
    private static final float MAX_ACCURACY_METERS = 30f;
    private static final double MAX_SPEED_MPS = 12.0;
    private static final double MIN_SEGMENT_METERS = 2.0;
    private static final long WINDOW_MILLIS = 30_000;
    private static final long MIN_SPAN_MILLIS = 10_000;
    private static final long GAP_MILLIS = 15_000;

    private double distanceMeters;
    private boolean hasLast;
    private double lastLat;
    private double lastLon;
    private long lastTime;
    private long firstSteps = -1;
    private long latestSteps;
    private boolean paused;
    private long pausedAtSteps = -1;
    private long skippedSteps;
    private final ArrayDeque<double[]> distanceWindow = new ArrayDeque<>();
    private final ArrayDeque<double[]> stepWindow = new ArrayDeque<>();
    private final ArrayList<double[]> route = new ArrayList<>();

    /** Trả về true nếu điểm hợp lệ và được dùng. */
    boolean addPoint(double lat, double lon, float accuracy, long timeMs) {
        if (paused) {
            return false;
        }
        if (accuracy > MAX_ACCURACY_METERS) {
            return false;
        }
        if (hasLast && timeMs - lastTime > GAP_MILLIS) {
            hasLast = false; // mất GPS một lúc: không cộng đoạn không có tín hiệu
            distanceWindow.clear();
        }
        if (!hasLast) {
            setLast(lat, lon, timeMs);
            distanceWindow.addLast(new double[]{timeMs, distanceMeters});
            route.add(new double[]{lat, lon});
            return true;
        }
        double seconds = (timeMs - lastTime) / 1000.0;
        if (seconds <= 0) {
            return false;
        }
        double meters = distanceBetween(lastLat, lastLon, lat, lon);
        if (meters / seconds > MAX_SPEED_MPS || meters < MIN_SEGMENT_METERS) {
            return false;
        }
        distanceMeters += meters;
        setLast(lat, lon, timeMs);
        distanceWindow.addLast(new double[]{timeMs, distanceMeters});
        route.add(new double[]{lat, lon});
        return true;
    }

    void addSteps(long cumulative, long timeMs) {
        if (firstSteps < 0) {
            firstSteps = cumulative;
        }
        latestSteps = cumulative;
        if (!paused) {
            stepWindow.addLast(new double[]{timeMs, cumulative});
        }
    }

    long stepsDuringRun() {
        if (firstSteps < 0) {
            return 0;
        }
        long inPause = paused && pausedAtSteps >= 0 ? latestSteps - pausedAtSteps : 0;
        return Math.max(0, latestSteps - firstSteps - skippedSteps - inPause);
    }

    void pause() {
        paused = true;
        pausedAtSteps = firstSteps < 0 ? -1 : latestSteps;
    }

    void resume() {
        paused = false;
        if (pausedAtSteps >= 0) {
            skippedSteps += latestSteps - pausedAtSteps; // bước đi trong lúc dừng không được tính
        }
        pausedAtSteps = -1;
        hasLast = false; // điểm GPS kế tiếp bắt đầu đoạn mới
        distanceWindow.clear();
        stepWindow.clear();
    }


    double distanceMeters() {
        return distanceMeters;
    }


    /** Pace trong 30 giây gần nhất (giây/km), NaN nếu chưa đủ dữ liệu. */
    double currentPace(long nowMs) {
        double[] range = range(distanceWindow, nowMs);
        if (range == null || range[1] < 5) {
            return Double.NaN;
        }
        return range[0] / range[1]; // ms chia mét bằng giây trên km
    }

    /** Nhịp bước trong 30 giây gần nhất (bước/phút), NaN nếu chưa đủ dữ liệu. */
    double cadence(long nowMs) {
        double[] range = range(stepWindow, nowMs);
        if (range == null) {
            return Double.NaN;
        }
        return range[1] * 60000.0 / range[0];
    }

    /** Đường chạy giảm mẫu còn tối đa maxPoints điểm. */
    List<double[]> route(int maxPoints) {
        if (route.size() <= maxPoints) {
            return new ArrayList<>(route);
        }
        List<double[]> out = new ArrayList<>(maxPoints);
        double step = (route.size() - 1) / (double) (maxPoints - 1);
        for (int i = 0; i < maxPoints; i++) {
            out.add(route.get((int) Math.round(i * step)));
        }
        return out;
    }

    static double paceSecPerKm(double meters, double seconds) {
        if (meters < 10 || seconds <= 0) {
            return Double.NaN;
        }
        return seconds / (meters / 1000.0);
    }

    static double distanceBetween(double lat1, double lon1, double lat2, double lon2) {
        double r = 6371000.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * r * Math.asin(Math.min(1, Math.sqrt(a)));
    }

    private void setLast(double lat, double lon, long timeMs) {
        hasLast = true;
        lastLat = lat;
        lastLon = lon;
        lastTime = timeMs;
    }

    /** Trả về {khoảng thời gian ms, mức tăng} trong cửa sổ 30 giây tính đến now. */
    private static double[] range(ArrayDeque<double[]> window, long nowMs) {
        while (!window.isEmpty() && nowMs - window.peekFirst()[0] > WINDOW_MILLIS) {
            window.pollFirst();
        }
        if (window.isEmpty()) {
            return null;
        }
        double[] first = window.peekFirst();
        double[] last = window.peekLast();
        double span = nowMs - first[0];
        if (span < MIN_SPAN_MILLIS) {
            return null;
        }
        return new double[]{span, last[1] - first[1]};
    }
}