package com.example.stepwise;

import static org.junit.Assert.*;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import org.junit.Test;

public class EmailVerificationGateTest {
    private Map<String, Object> claims(String provider) {
        Map<String, Object> firebase = new HashMap<>();
        firebase.put("sign_in_provider", provider);
        return Collections.singletonMap("firebase", firebase);
    }

    @Test public void recognizesPasswordProvider() {
        assertTrue(EmailVerificationGate.isPasswordProvider(claims("password")));
        assertFalse(EmailVerificationGate.isPasswordProvider(claims("google.com")));
        assertFalse(EmailVerificationGate.isPasswordProvider(Collections.emptyMap()));
    }
}
