package com.lankaspot.server.dto.admin;

import java.time.Instant;
import java.util.UUID;

public record DeadLetterRetryResponseData(
        UUID deadLetterId,
        UUID newEventId,
        String topic,
        Instant publishedAt
) {
}
