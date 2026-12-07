package com.datashifter.adapter.spanner.writer;

/**
 * Factory that selects the active {@link SpannerConnectionStrategy} based on
 * {@code spannerMode}, {@code datashifter.spanner.mode} system property,
 * or {@code DATASHIFTER_SPANNER_MODE} environment variable.
 */
public class SpannerStrategyFactory {

    private static final String DEFAULT_EMULATOR_HOST = "spanner-emulator:9010";

    private SpannerStrategyFactory() {}

    public static SpannerConnectionStrategy getStrategy(String configMode, String configEmulatorHost) {
        String modeStr = firstNonBlank(
                configMode,
                System.getProperty("datashifter.spanner.mode"),
                System.getenv("DATASHIFTER_SPANNER_MODE"),
                "EMULATOR"
        );
        SpannerMode mode = SpannerMode.fromString(modeStr);
        if (mode == SpannerMode.OFFICIAL) {
            return new OfficialSpannerStrategy();
        }
        String emulatorHost = firstNonBlank(
                configEmulatorHost,
                System.getProperty("datashifter.spanner.emulator-host"),
                System.getenv("SPANNER_EMULATOR_HOST"),
                DEFAULT_EMULATOR_HOST
        );
        return new EmulatorSpannerStrategy(emulatorHost);
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v.trim();
            }
        }
        return null;
    }
}
