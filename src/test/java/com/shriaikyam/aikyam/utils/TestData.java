package com.shriaikyam.aikyam.utils;

/** Backend test data the suite depends on, overridable per run with -D properties. */
public final class TestData {

    private TestData() {
    }

    /** The temple the test account can act as: {@code -Dappium.templeAccount}, default the
     * seeded simulator account's temple. */
    public static String templeAccountName() {
        return System.getProperty("appium.templeAccount", "Chennakesava Temple");
    }
}
