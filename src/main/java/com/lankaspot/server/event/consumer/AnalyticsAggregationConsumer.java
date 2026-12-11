package com.lankaspot.server.event.consumer;

import com.lankaspot.server.event.model.analyticsAggregation.AnalyticsAggregationEvent;
import com.lankaspot.server.service.AdvertisementMetadataAggregationService;
import com.lankaspot.server.service.ListingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class AnalyticsAggregationConsumer {
    private final AdvertisementMetadataAggregationService metadataAggregationService;
    private final ListingsService listingsService;

    public void consume(AnalyticsAggregationEvent event) {
        int updatedRows = metadataAggregationService.aggregateTotalsFromDaily();
        if (updatedRows > 0) {
            listingsService.incrementListingVersion();
        }

        log.info("Consumed analytics aggregation event eventId={} scheduler={} updatedRows={}",
                event.id(), event.body() == null ? null : event.body().schedulerName(), updatedRows);
    }
}


