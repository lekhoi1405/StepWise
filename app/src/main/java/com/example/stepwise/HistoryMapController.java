package com.example.stepwise;

import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.FrameLayout;
import androidx.core.content.ContextCompat;
import com.example.stepwise.databinding.ActivityHistoryBinding;
import java.util.ArrayList;
import java.util.List;
import org.maplibre.android.MapLibre;
import org.maplibre.android.annotations.MarkerOptions;
import org.maplibre.android.annotations.PolylineOptions;
import org.maplibre.android.camera.CameraUpdateFactory;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.geometry.LatLngBounds;
import org.maplibre.android.maps.MapView;

/** Bản đồ chỉ được tải khi người dùng yêu cầu; tuyến không được gửi tới Gemini. */
final class HistoryMapController {
    private final HistoryActivity activity;
    private final ActivityHistoryBinding views;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<LatLng> points = new ArrayList<>();
    private MapView mapView;
    private int generation;
    private boolean ready;
    HistoryMapController(HistoryActivity activity, ActivityHistoryBinding views) {
        this.activity = activity; this.views = views;
        views.historyMapOpen.setOnClickListener(v -> open());
        views.historyMapLogo.setOnClickListener(v -> link("https://www.maptoolkit.org/"));
        views.historyMapCopyrightProvider.setOnClickListener(v -> link("https://www.maptoolkit.com/copyright/"));
        views.historyMapCopyrightOsm.setOnClickListener(v -> link("https://www.openstreetmap.org/copyright"));
    }
    private void link(String url) {
        try { activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
        catch (android.content.ActivityNotFoundException ignored) { }
    }
    void setRoute(List<double[]> route) {
        close(); points.clear();
        for (double[] p : route) {
            if (p != null && p.length >= 2 && Double.isFinite(p[0]) && Double.isFinite(p[1])
                    && Math.abs(p[0]) <= 90 && Math.abs(p[1]) <= 180) points.add(new LatLng(p[0], p[1]));
        }
        views.historyMapOpen.setEnabled(true);
        views.historyMapOpen.setVisibility(points.size() >= 2 ? View.VISIBLE : View.GONE);
        if (points.size() >= 2) views.historyMapStatus.setText(R.string.map_privacy);
        else views.historyMapStatus.setText("");
    }
    private void open() {
        if (points.size() < 2 || activity.isFinishing() || mapView != null) return;
        closeMapOnly();
        views.historyMapOpen.setEnabled(false);
        int request = ++generation;
        ready = false;
        views.historyMapStatus.setText(R.string.map_loading);
        try {
            MapLibre.getInstance(activity.getApplicationContext());
            mapView = new MapView(activity);
            views.historyMapHost.addView(mapView, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
            views.historyMapFrame.setVisibility(View.VISIBLE);
            mapView.onCreate(null); mapView.onStart(); mapView.onResume();
            mapView.addOnDidFailLoadingMapListener(error -> fail(request));
            mapView.getMapAsync(map -> map.setStyle("https://styles.maptoolkit.org/summer.json", style -> {
                if (request != generation || mapView == null || activity.isFinishing()) return;
                ready = true;
                map.getUiSettings().setLogoEnabled(false);
                map.getUiSettings().setAttributionGravity(android.view.Gravity.TOP | android.view.Gravity.END);
                map.addPolyline(new PolylineOptions().addAll(points).color(
                        ContextCompat.getColor(activity, R.color.stepwise_primary)).width(5f));
                map.addMarker(new MarkerOptions().position(points.get(0)).title(activity.getString(R.string.map_start)));
                map.addMarker(new MarkerOptions().position(points.get(points.size() - 1)).title(activity.getString(R.string.map_end)));
                views.historyMapFrame.setVisibility(View.VISIBLE);
                views.historyRoute.setVisibility(View.GONE);
                views.historyMapOpen.setVisibility(View.GONE);
                views.historyMapStatus.setText(R.string.map_privacy);
                mapView.post(() -> {
                    if (request != generation || mapView == null) return;
                    try {
                        LatLngBounds bounds = new LatLngBounds.Builder().includes(points).build();
                        map.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, 48));
                    } catch (RuntimeException e) {
                        map.moveCamera(CameraUpdateFactory.newLatLngZoom(points.get(0), 14));
                    }
                });
            }));
            handler.postDelayed(() -> { if (request == generation && !ready) fail(request); }, 15000);
        } catch (RuntimeException | LinkageError e) { fail(request); }
    }
    private void fail(int request) {
        if (request != generation) return;
        closeMapOnly();
        views.historyMapStatus.setText(R.string.map_failed);
        views.historyMapOpen.setVisibility(View.VISIBLE);
        handler.postDelayed(() -> { if (mapView == null) views.historyMapOpen.setEnabled(true); }, 1000);
    }
    private void closeMapOnly() {
        generation++; ready = false;
        views.historyMapFrame.setVisibility(View.GONE);
        views.historyRoute.setVisibility(View.VISIBLE);
        if (mapView != null) {
            try { mapView.onPause(); mapView.onStop(); mapView.onDestroy(); }
            catch (RuntimeException ignored) { }
            views.historyMapHost.removeView(mapView); mapView = null;
        }
    }
    void close() {
        handler.removeCallbacksAndMessages(null);
        closeMapOnly();
        views.historyMapStatus.setText("");
    }
}
