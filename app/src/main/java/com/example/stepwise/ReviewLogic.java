package com.example.stepwise;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.util.Locale;

/** Nhận xét hằng ngày theo luật (07A). Không chẩn đoán, không tự đổi mục tiêu. */
final class ReviewLogic {
    static final int MIN_DAYS = 3;                  // ít nhất 3 ngày có bước mới tính trung bình
    private static final double HIGH = 1.10;
    private static final double LOW = 0.90;
    private static final double MAX_INCREASE = 1.10; // gợi ý không vượt khoảng 10% so với trung bình
    private static final String VERSION = "v1";

    static final class Input {
        final LocalDate today;
        final Double yesterdaySteps;     // null = thiếu dữ liệu
        final Double averageSteps;       // trung bình 7 ngày trước hôm qua, null nếu chưa đủ ngày
        final int daysWithSteps;
        final Double yesterdayGoal;      // mục tiêu bước áp dụng cho hôm qua, null nếu không có
        final Double longestRunMeters;   // buổi chạy dài nhất trong 7 ngày gần nhất, null nếu không có
        final int runCount;
        final String activityLevel;      // low, moderate, high hoặc null

        Input(LocalDate today, Double yesterdaySteps, Double averageSteps, int daysWithSteps,
              Double yesterdayGoal, Double longestRunMeters, int runCount, String activityLevel) {
            this.today = today;
            this.yesterdaySteps = yesterdaySteps;
            this.averageSteps = averageSteps;
            this.daysWithSteps = daysWithSteps;
            this.yesterdayGoal = yesterdayGoal;
            this.longestRunMeters = longestRunMeters;
            this.runCount = runCount;
            this.activityLevel = activityLevel;
        }
    }

    static final class Result {
        final String text;
        final String inputHash;

        Result(String text, String inputHash) {
            this.text = text;
            this.inputHash = inputHash;
        }
    }

    static Result review(Input in) {
        String key = VERSION + "|" + in.today + "|" + in.yesterdaySteps + "|" + in.averageSteps
                + "|" + in.daysWithSteps + "|" + in.yesterdayGoal + "|" + in.longestRunMeters
                + "|" + in.runCount + "|" + in.activityLevel;
        return new Result(buildText(in), Integer.toHexString(key.hashCode()));
    }

    private static String buildText(Input in) {
        boolean noData = in.yesterdaySteps == null && in.averageSteps == null && in.runCount == 0;
        if (noData) {
            return "low".equals(in.activityLevel)
                    ? "Chưa có đủ dữ liệu để nhận xét. Bạn có thể bắt đầu bằng một buổi đi bộ nhẹ khoảng 15 đến 20 phút hôm nay."
                    : "Chưa có đủ dữ liệu để nhận xét. Hãy ghi lại vài ngày vận động để StepWise so sánh giúp bạn.";
        }
        NumberFormat nf = NumberFormat.getIntegerInstance(new Locale("vi", "VN"));
        StringBuilder sb = new StringBuilder();
        if (in.yesterdaySteps == null) {
            sb.append("Hôm qua chưa có dữ liệu bước.");
        } else {
            sb.append("Hôm qua bạn đi khoảng ").append(nf.format(Math.round(in.yesterdaySteps))).append(" bước");
            if (in.averageSteps != null && in.averageSteps > 0) {
                double ratio = in.yesterdaySteps / in.averageSteps;
                long percent = Math.round(Math.abs(ratio - 1) * 100);
                if (ratio >= HIGH) {
                    sb.append(", cao hơn khoảng ").append(percent).append("% so với trung bình 7 ngày trước đó");
                } else if (ratio <= LOW) {
                    sb.append(", thấp hơn khoảng ").append(percent).append("% so với trung bình 7 ngày trước đó");
                } else {
                    sb.append(", gần bằng trung bình 7 ngày trước đó");
                }
            }
            sb.append(".");
        }
        if (in.yesterdayGoal != null && in.yesterdaySteps != null) {
            if (in.yesterdaySteps >= in.yesterdayGoal) {
                sb.append(" Bạn đã đạt mục tiêu bước hôm qua.");
            } else {
                long percent = (long) Math.floor(in.yesterdaySteps / in.yesterdayGoal * 100);
                sb.append(" Bạn đạt khoảng ").append(percent).append("% mục tiêu bước hôm qua.");
            }
        }
        if (in.runCount > 0) {
            if (in.longestRunMeters != null) {
                sb.append(" Buổi chạy dài nhất trong 7 ngày qua là ")
                        .append(String.format(Locale.getDefault(), "%.2f", in.longestRunMeters / 1000.0))
                        .append(" km.");
            } else {
                sb.append(" Bạn có ").append(in.runCount).append(" buổi chạy trong 7 ngày qua.");
            }
        }
        if (in.averageSteps != null && in.averageSteps > 0) {
            long suggested = Math.round(in.averageSteps * MAX_INCREASE / 100.0) * 100;
            sb.append(" Gợi ý hôm nay: giữ quanh mức trung bình, có thể tăng nhẹ lên khoảng ")
                    .append(nf.format(suggested))
                    .append(" bước (không quá khoảng 10% so với trung bình). Bạn tự quyết định mục tiêu của mình.");
        } else {
            sb.append(" Hãy ghi thêm vài ngày dữ liệu để có gợi ý theo mức vận động của bạn.");
        }
        return sb.toString();
    }
}