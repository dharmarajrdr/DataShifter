package com.datashifter.connector.spi.adapters.spanner;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Factory that selects the active {@link SpannerConnectionStrategy} based on
 * {@code datashifter.spanner.mode} ({@code EMULATOR} or {@code OFFICIAL}).
 */
@Component
public class SpannerStrategyFactory {

    private final SpannerMode mode;
    private final String emulatorHost;

    public SpannerStrategyFactory(
            @Value("${datashifter.spanner.mode:EMULATOR}") String mode,
            @Value("${datashifter.spanner.emulator-host:spanner-emulator:9010}") String emulatorHost) {
        this.mode = SpannerMode.fromString(mode);
        this.emulatorHost = emulatorHost;
    }

    public SpannerConnectionStrategy getStrategy() {
        return switch (mode) {
            case OFFICIAL -> new OfficialSpannerStrategy();
            case EMULATOR -> new EmulatorSpannerStrategy(emulatorHost);
        };
    }

    public SpannerMode getMode() {
        return mode;
    }
}
