package com.lankaspot.server.event.model.deleteRemovalRequiredAssets;

public record DeleteRemovalRequiredAssetsEventBody(
        String schedulerName,
        long lastProcessedQuoteId
) {
}
