package com.lankaspot.server.dto.admin;

import com.lankaspot.server.enums.DeadLetterStatus;

import java.time.Instant;
import java.util.UUID;

public record DeadLetterEventResponseData(
        UUID id,
        UUID eventId,
        String originalTopic,
        String consumerGroup,
        Integer partitionNumber,
        Long offsetNumber,
        String payload,
        String exceptionClass,
        String exceptionMessage,
        Instant failedAt,
        DeadLetterStatus status
) {
}
