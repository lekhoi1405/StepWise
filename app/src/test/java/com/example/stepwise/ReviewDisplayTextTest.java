package com.example.stepwise;

import static org.junit.Assert.*;
import org.junit.Test;

public class ReviewDisplayTextTest {
    @Test public void hidesMissingWithoutChangingRecordedValues() {
        assertEquals("", ReviewDisplayText.visible("Chưa có đủ dữ liệu để nhận xét. Hãy ghi lại vài ngày."));
        assertEquals("Bạn có 2 buổi chạy.", ReviewDisplayText.visible(
                "Hôm qua chưa có dữ liệu bước. Bạn có 2 buổi chạy."));
        assertEquals("Hôm qua bạn đi khoảng 0 bước.",
                ReviewDisplayText.visible("Hôm qua bạn đi khoảng 0 bước."));
        assertEquals("Không tải được dữ liệu.", ReviewDisplayText.visible("Không tải được dữ liệu."));
    }
}
