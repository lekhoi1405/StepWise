package com.example.stepwise;

import static org.junit.Assert.*;
import org.junit.Test;

public class AiGoalSafetyTest {
    @Test public void blocksUnverifiableTargetsWithoutBlockingGeneralChat() {
        assertTrue(AiGoalSafety.unsafeGoal(true, "Tôi có đề xuất."));
        assertTrue(AiGoalSafety.unsafeGoal(false, "Mục tiêu 9000 bước."));
        assertTrue(AiGoalSafety.unsafeGoal(false, "Gợi ý ba kilomet."));
        assertTrue(AiGoalSafety.unsafeGoal(false, "Bạn nên đi 10000 bước."));
        assertFalse(AiGoalSafety.unsafeGoal(false, "Hãy nghỉ khi mệt và vận động phù hợp."));
        assertFalse(AiGoalSafety.unsafeGoal(false, "Hôm qua ghi nhận 500 bước."));
    }
}
