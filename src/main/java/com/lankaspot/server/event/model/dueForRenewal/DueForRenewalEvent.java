package com.lankaspot.server.event.model.dueForRenewal;

import java.time.Instant;
import java.util.UUID;

public record DueForRenewalEvent(
        UUID id,
        Instant publishedAt,
        DueForRenewalEventBody body
) {
}
