package com.example.stepwise;

import static com.example.stepwise.ProfileInput.Measure.AGE;
import static com.example.stepwise.ProfileInput.Measure.HEIGHT;
import static com.example.stepwise.ProfileInput.Measure.WEIGHT;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

import org.junit.Test;

import java.util.Locale;

public class ProfileInputTest {
    private static final Locale VIETNAM = Locale.forLanguageTag("vi-VN");

    @Test
    public void validatesNameAfterTrimmingWhitespace() throws Exception {
        assertEquals("An Nguyễn", ProfileInput.name(" \u00a0An Nguyễn\t "));
        assertEquals(ProfileInput.Problem.REQUIRED,
                assertThrows(ProfileInput.Invalid.class, () -> ProfileInput.name("\u00a0 \t")).problem);
        assertEquals(60, ProfileInput.name(letters(60)).length());
        assertEquals(ProfileInput.Problem.TOO_LONG,
                assertThrows(ProfileInput.Invalid.class, () -> ProfileInput.name(letters(61))).problem);
    }

    @Test
    public void acceptsOptionalValuesAsAbsent() throws Exception {
        for (ProfileInput.Measure measure : ProfileInput.Measure.values()) {
            assertNull(ProfileInput.measurement("", measure, VIETNAM));
            assertNull(ProfileInput.measurement("\u00a0 ", measure, VIETNAM));
        }
    }

    @Test
    public void validatesBoundariesAndIntegerAge() throws Exception {
        assertEquals(1, ProfileInput.measurement("1", AGE, VIETNAM));
        assertEquals(120, ProfileInput.measurement("120", AGE, VIETNAM));
        reject("0", AGE, ProfileInput.Problem.OUT_OF_RANGE);
        reject("121", AGE, ProfileInput.Problem.OUT_OF_RANGE);
        reject("20,5", AGE, ProfileInput.Problem.INVALID_NUMBER);
        assertEquals(30.0, ProfileInput.measurement("30", HEIGHT, VIETNAM));
        assertEquals(270.0, ProfileInput.measurement("270", HEIGHT, VIETNAM));
        reject("29,99", HEIGHT, ProfileInput.Problem.OUT_OF_RANGE);
        reject("270,000000000000001", HEIGHT, ProfileInput.Problem.OUT_OF_RANGE);
        assertEquals(2.0, ProfileInput.measurement("2", WEIGHT, VIETNAM));
        assertEquals(500.0, ProfileInput.measurement("500", WEIGHT, VIETNAM));
        reject("501", WEIGHT, ProfileInput.Problem.OUT_OF_RANGE);
        reject("-10", WEIGHT, ProfileInput.Problem.OUT_OF_RANGE);
    }

    @Test
    public void readsOnlyLocaleDecimalSeparator() throws Exception {
        assertEquals(165.5, ProfileInput.measurement(" 165,5 ", HEIGHT, VIETNAM));
        assertEquals(62.25, ProfileInput.measurement("62.25", WEIGHT, Locale.US));
        reject("165.5", HEIGHT, ProfileInput.Problem.INVALID_NUMBER);
        reject("1.165,5", HEIGHT, ProfileInput.Problem.INVALID_NUMBER);
        reject("65,5,2", WEIGHT, ProfileInput.Problem.INVALID_NUMBER);
        assertThrows(ProfileInput.Invalid.class, () -> ProfileInput.measurement("62,25", WEIGHT, Locale.US));
    }

    @Test
    public void rejectsNonFiniteMalformedAndIncompleteValues() {
        for (String value : new String[] { "NaN", "Infinity", "∞", "1e2", "65 kg", "65,", "-",
                "65 0", "1/2" }) {
            reject(value, WEIGHT, ProfileInput.Problem.INVALID_NUMBER);
        }
    }

    private static String letters(int count) {
        return new String(new char[count]).replace('\0', 'a');
    }

    private static void reject(String value, ProfileInput.Measure measure, ProfileInput.Problem expected) {
        assertEquals(expected, assertThrows(ProfileInput.Invalid.class,
                () -> ProfileInput.measurement(value, measure, VIETNAM)).problem);
    }
}
