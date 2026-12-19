package com.lankaspot.server.service.kafka;

import com.lankaspot.server.event.model.deleteRemovalRequiredAssets.DeleteRemovalRequiredAssetsEvent;
import com.lankaspot.server.event.model.deleteRemovalRequiredAssets.DeleteRemovalRequiredAssetsEventBody;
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
public class DeleteRemovalRequiredAssetsProducer {
    private final KafkaTemplate<String, DeleteRemovalRequiredAssetsEvent> kafkaTemplate;

    @Value("${lankaspot.kafka.topics.delete-removal-required-assets:delete-removal-required-assets}")
    private String topic;

    public CompletableFuture<SendResult<String, DeleteRemovalRequiredAssetsEvent>> publish(String schedulerName, long lastProcessedQuoteId) {
        DeleteRemovalRequiredAssetsEvent event = new DeleteRemovalRequiredAssetsEvent(
                UUID.randomUUID(),
                Instant.now(),
                new DeleteRemovalRequiredAssetsEventBody(schedulerName, lastProcessedQuoteId)
        );

        log.info("Publishing delete removal required assets event eventId={} scheduler={}",
                event.id(), schedulerName);

        return kafkaTemplate.send(topic, schedulerName, event)
                .whenComplete((result, exception) -> {
                    if (exception != null) {
                        log.error("Failed to publish delete removal required assets event eventId={} scheduler={}",
                                event.id(), schedulerName, exception);
                    }
                });
    }
}
