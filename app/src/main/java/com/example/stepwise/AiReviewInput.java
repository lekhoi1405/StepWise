package com.example.stepwise;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.Locale;

/** Hash tương thích với bản AI đã lưu trước đây. */
final class AiReviewInput {
    private AiReviewInput() {}

    static String hash(LocalDate day, long steps) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(
                    ("steps-v1|" + day + "|" + steps).getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder();
            for (byte b : digest) result.append(String.format(Locale.ROOT, "%02x", b & 255));
            return result.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static String summaryHash(LocalDate day, String summary) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(
                    ("summary-v1|" + day + "|" + summary).getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder();
            for (byte b : digest) result.append(String.format(Locale.ROOT, "%02x", b & 255));
            return result.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static boolean unchanged(boolean hasReview, String oldHash, String newHash) {
        return hasReview && oldHash != null && !oldHash.isEmpty() && oldHash.equals(newHash);
    }
}
