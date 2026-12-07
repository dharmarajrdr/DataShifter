package com.datashifter.connector.spi.adapters.spanner;

/**
 * Supported Spanner connection modes configurable via {@code datashifter.spanner.mode}.
 */
public enum SpannerMode {
    EMULATOR,
    OFFICIAL;

    public static SpannerMode fromString(String value) {
        if (value == null || value.isBlank()) {
            return OFFICIAL;
        }
        return SpannerMode.valueOf(value.trim().toUpperCase());
    }
}
