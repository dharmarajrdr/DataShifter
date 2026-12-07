package com.datashifter.connector.spi.adapters.spanner;

import com.google.cloud.NoCredentials;
import com.google.cloud.spanner.SpannerOptions;

/**
 * Connects to the local Docker Spanner Emulator without credentials.
 */
public class EmulatorSpannerStrategy implements SpannerConnectionStrategy {

    private final String emulatorHost;

    public EmulatorSpannerStrategy(String emulatorHost) {
        this.emulatorHost = emulatorHost;
    }

    @Override
    public void configure(SpannerOptions.Builder builder, String jsonKey) {
        builder.setEmulatorHost(emulatorHost)
                .setCredentials(NoCredentials.getInstance());
    }
}
