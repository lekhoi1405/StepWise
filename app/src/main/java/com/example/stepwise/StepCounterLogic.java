package com.example.stepwise;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Tính số bước trong ngày từ bộ đếm tích lũy của cảm biến TYPE_STEP_COUNTER.
 * Không dùng Android nên chạy được trong unit test trên máy tính.
 *
 * Quy ước lưu (khớp docs/DATA-CONTRACT.md, nhánh steps/{ngày}):
 *   stepCount = số bước đã quan sát được trong ngày
 *   baseline  = giá trị cảm biến tại mốc, sao cho stepCount = giá trị cảm biến - baseline
 * Lần quan sát đầu tiên trong ngày chỉ đặt mốc, không suy ra số bước trước đó.
 */
final class StepCounterLogic {
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private StepCounterLogic() {
    }

    /** Khóa ngày yyyy-MM-dd theo giờ Việt Nam. */
    static String dayKey(long epochMillis) {
        return DAY.format(Instant.ofEpochMilli(epochMillis).atZone(ZONE));
    }

    static final class Record {
        final long stepCount;
        final long baseline;

        Record(long stepCount, long baseline) {
            this.stepCount = stepCount;
            this.baseline = baseline;
        }

        /** Giá trị cảm biến ở lần quan sát gần nhất. */
        long lastSensorValue() {
            return stepCount + baseline;
        }
    }

    /**
     * Cập nhật bản ghi ngày theo giá trị cảm biến mới. Trả về chính previous nếu không có gì đổi.
     * previous = null nghĩa là chưa có bản ghi của ngày này.
     */
    static Record next(Record previous, long sensorValue) {
        if (sensorValue < 0) {
            return previous;
        }
        if (previous == null) {
            return new Record(0, sensorValue);
        }
        if (sensorValue >= previous.lastSensorValue()) {
            long count = sensorValue - previous.baseline;
            return count == previous.stepCount ? previous : new Record(count, previous.baseline);
        }
        // Giá trị cảm biến nhỏ đi: máy đã khởi động lại, bộ đếm bắt đầu lại từ 0.
        // Cộng dồn phần đã có: stepCount mới = cũ + giá trị hiện tại, baseline = -cũ (có thể âm).
        return new Record(previous.stepCount + sensorValue, -previous.stepCount);
    }
}
