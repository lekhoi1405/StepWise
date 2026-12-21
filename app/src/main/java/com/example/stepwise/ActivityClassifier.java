package com.example.stepwise;

import android.content.Context;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;
import org.tensorflow.lite.Interpreter;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Nhận dạng đứng yên (0), đi bộ (1), chạy (2) từ gia tốc kế bằng model trong assets. */
final class ActivityClassifier {
    private static final String MODEL_FILE = "stepwise_activity.tflite";
    private static final String PREPROCESSING_FILE = "preprocessing.json";

    private final Interpreter interpreter;
    private final int window;
    private final int step;
    private final long periodNanos;
    private final float[] mean = new float[3];
    private final float[] std = new float[3];
    private final float[][] ring;
    private final int[] recent = new int[3];
    private int recentCount;
    private int head;
    private int filled;
    private int sinceLast;
    private long nextSampleNanos = -1;

    private ActivityClassifier(Interpreter interpreter, int window, int step, int hz,
                               JSONArray meanArray, JSONArray stdArray) throws Exception {
        this.interpreter = interpreter;
        this.window = window;
        this.step = step;
        this.periodNanos = 1_000_000_000L / hz;
        this.ring = new float[window][3];
        for (int i = 0; i < 3; i++) {
            mean[i] = (float) meanArray.getDouble(i);
            std[i] = (float) stdArray.getDouble(i);
        }
    }

    /** Trả về null nếu không nạp được model (xem Logcat, thẻ StepWise). */
    static ActivityClassifier create(Context context) {
        try {
            byte[] modelBytes = readAll(context.getAssets().open(MODEL_FILE));
            ByteBuffer buffer = ByteBuffer.allocateDirect(modelBytes.length)
                    .order(ByteOrder.nativeOrder());
            buffer.put(modelBytes);
            buffer.rewind();
            JSONObject json = new JSONObject(
                    new String(readAll(context.getAssets().open(PREPROCESSING_FILE)), "UTF-8"));
            JSONObject normalization = json.getJSONObject("normalization");
            return new ActivityClassifier(new Interpreter(buffer),
                    json.getInt("window_samples"), json.getInt("step_samples"),
                    json.getInt("sampling_hz"),
                    normalization.getJSONArray("mean"), normalization.getJSONArray("std"));
        } catch (Exception error) {
            Log.w("StepWise", "Không nạp được model nhận dạng hoạt động", error);
            return null;
        }
    }

    /**
     * Nhận một mẫu gia tốc (m/s2, gồm trọng lực). Trả về nhãn đã làm mượt (0, 1, 2)
     * khi vừa có dự đoán mới, ngược lại trả về -1.
     */
    int addSample(long timestampNanos, float x, float y, float z) {
        if (nextSampleNanos < 0 || timestampNanos - nextSampleNanos > 4 * periodNanos) {
            nextSampleNanos = timestampNanos; // lần đầu hoặc bị trễ lớn
        }
        if (timestampNanos + periodNanos / 4 < nextSampleNanos) {
            return -1; // giảm mẫu về tần số lúc huấn luyện
        }
        nextSampleNanos += periodNanos;
        ring[head][0] = x;
        ring[head][1] = y;
        ring[head][2] = z;
        head = (head + 1) % window;
        if (filled < window) {
            filled++;
        }
        sinceLast++;
        if (filled < window || sinceLast < step) {
            return -1;
        }
        sinceLast = 0;
        return classify();
    }

    void close() {
        interpreter.close();
    }

    private int classify() {
        float[][][] input = new float[1][window][3];
        for (int i = 0; i < window; i++) {
            float[] sample = ring[(head + i) % window]; // từ mẫu cũ nhất đến mới nhất
            for (int axis = 0; axis < 3; axis++) {
                input[0][i][axis] = (sample[axis] - mean[axis]) / std[axis];
            }
        }
        float[][] output = new float[1][3];
        interpreter.run(input, output);
        int best = 0;
        for (int i = 1; i < 3; i++) {
            if (output[0][i] > output[0][best]) {
                best = i;
            }
        }
        // Làm mượt: bỏ phiếu qua 3 dự đoán gần nhất, hòa thì lấy dự đoán mới nhất
        recent[recentCount % 3] = best;
        recentCount++;
        int[] votes = new int[3];
        for (int i = 0; i < Math.min(recentCount, 3); i++) {
            votes[recent[i]]++;
        }
        int winner = best;
        for (int k = 0; k < 3; k++) {
            if (votes[k] > votes[winner]) {
                winner = k;
            }
        }
        return winner;
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n;
        while ((n = in.read(buffer)) > 0) {
            out.write(buffer, 0, n);
        }
        in.close();
        return out.toByteArray();
    }
}