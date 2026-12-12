package com.datashifter.connector.spi.adapters.spanner;

import com.datashifter.common.gcp.GcpCredentialsHelper;
import com.google.cloud.spanner.SpannerOptions;

/**
 * Connects exclusively to Official Google Cloud Spanner using Service Account JSON
 * or Application Default Credentials, ignoring any local emulator environment settings.
 */
public class OfficialSpannerStrategy implements SpannerConnectionStrategy {

    private static final String OFFICIAL_SPANNER_HOST = "https://spanner.googleapis.com:443";

    @Override
    public void configure(SpannerOptions.Builder builder, String jsonKey) throws Exception {
        builder.setHost(OFFICIAL_SPANNER_HOST);
        GcpCredentialsHelper.fromJson(jsonKey).ifPresent(builder::setCredentials);
    }
}
