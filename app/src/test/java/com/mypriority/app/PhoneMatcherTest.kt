package com.mypriority.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMatcherTest {
    @Test fun exactNumbersMatch() {
        assertTrue(PhoneMatcher.matches("+1 202 555 0142", "+12025550142"))
    }

    @Test fun countryCodeDifferencesMatchByLastTenDigits() {
        assertTrue(PhoneMatcher.matches("+7 999 123-45-67", "8 (999) 123-45-67"))
    }

    @Test fun unrelatedNumbersDoNotMatch() {
        assertFalse(PhoneMatcher.matches("+7 999 123-45-67", "+7 901 555-12-34"))
    }

    @Test fun emptyNumbersNeverMatch() {
        assertFalse(PhoneMatcher.matches("", "+7 999 123-45-67"))
    }
}
