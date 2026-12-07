package com.datashifter.connector.spi.adapters.spanner;

import com.google.cloud.spanner.SpannerOptions;

/**
 * Strategy for configuring {@link SpannerOptions.Builder} for either
 * the Docker Spanner Emulator or Official Google Cloud Spanner.
 */
public interface SpannerConnectionStrategy {
    void configure(SpannerOptions.Builder builder, String jsonKey) throws Exception;
}
