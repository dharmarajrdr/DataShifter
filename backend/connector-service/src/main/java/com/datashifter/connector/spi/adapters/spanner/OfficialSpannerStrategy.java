package com.datashifter.connector.spi.adapters.spanner;

import com.google.auth.oauth2.ServiceAccountCredentials;
import com.google.cloud.spanner.SpannerOptions;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

/**
 * Connects exclusively to Official Google Cloud Spanner using Service Account JSON
 * or Application Default Credentials, ignoring any local emulator environment settings.
 */
public class OfficialSpannerStrategy implements SpannerConnectionStrategy {

    private static final String OFFICIAL_SPANNER_HOST = "https://spanner.googleapis.com:443";

    @Override
    public void configure(SpannerOptions.Builder builder, String jsonKey) throws Exception {
        builder.setHost(OFFICIAL_SPANNER_HOST);
        if (jsonKey != null && !jsonKey.isBlank() && jsonKey.trim().startsWith("{")) {
            builder.setCredentials(ServiceAccountCredentials.fromStream(
                    new ByteArrayInputStream(jsonKey.getBytes(StandardCharsets.UTF_8))));
        }
    }
}
