package com.lankaspot.server.event.model.analyticsAggregation;

import java.time.Instant;
import java.util.UUID;

public record AnalyticsAggregationEvent(
        UUID id,
        Instant publishedAt,
        AnalyticsAggregationEventBody body
) {
}

