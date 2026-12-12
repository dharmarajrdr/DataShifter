package com.datashifter.common.gcp;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.auth.oauth2.ServiceAccountCredentials;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * Shared helper for parsing GCP Service Account JSON credentials across
 * Google Cloud connectors and adapters (Spanner, Bigtable, GCS, etc.).
 */
public final class GcpCredentialsHelper {

    private GcpCredentialsHelper() {}

    /**
     * Parses a Service Account JSON key string into {@link GoogleCredentials}.
     * Returns {@link Optional#empty()} if {@code jsonKey} is null, blank, or not JSON.
     */
    public static Optional<GoogleCredentials> fromJson(String jsonKey) throws IOException {
        if (jsonKey == null || jsonKey.isBlank() || !jsonKey.trim().startsWith("{")) {
            return Optional.empty();
        }
        GoogleCredentials credentials = ServiceAccountCredentials.fromStream(
                new ByteArrayInputStream(jsonKey.getBytes(StandardCharsets.UTF_8)));
        return Optional.of(credentials);
    }
}
