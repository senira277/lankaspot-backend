package com.lankaspot.server.service.kafka;

import com.lankaspot.server.event.model.analyticsAggregation.AnalyticsAggregationEvent;
import com.lankaspot.server.event.model.analyticsAggregation.AnalyticsAggregationEventBody;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

@Service
@RequiredArgsConstructor
@Slf4j
public class AnalyticsAggregationProducer {
    private final KafkaTemplate<String, AnalyticsAggregationEvent> kafkaTemplate;

    @Value("${lankaspot.kafka.topics.analytics-aggregation:analytics-aggregation}")
    private String topic;

    public CompletableFuture<SendResult<String, AnalyticsAggregationEvent>> publish(String schedulerName) {
        AnalyticsAggregationEvent event = new AnalyticsAggregationEvent(
                UUID.randomUUID(),
                Instant.now(),
                new AnalyticsAggregationEventBody(schedulerName)
        );

        log.info("Publishing analytics aggregation event eventId={} scheduler={}",
                event.id(), schedulerName);

        return kafkaTemplate.send(topic, schedulerName, event)
                .whenComplete((result, exception) -> {
                    if (exception != null) {
                        log.error("Failed to publish analytics aggregation event eventId={} scheduler={}",
                                event.id(), schedulerName, exception);
                    }
                });
    }
}

