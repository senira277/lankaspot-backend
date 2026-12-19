package com.lankaspot.server.event.model.deleteRemovalRequiredAssets;

import java.time.Instant;
import java.util.UUID;

public record DeleteRemovalRequiredAssetsEvent(
        UUID id,
        Instant publishedAt,
        DeleteRemovalRequiredAssetsEventBody body
) {
}
