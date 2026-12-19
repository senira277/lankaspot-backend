package com.lankaspot.server.service.kafka;

import com.lankaspot.server.event.model.dueForRenewal.DueForRenewalEvent;
import com.lankaspot.server.event.model.dueForRenewal.DueForRenewalEventBody;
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
public class DueForRenewalProducer {
    private final KafkaTemplate<String, DueForRenewalEvent> kafkaTemplate;

    @Value("${lankaspot.kafka.topics.due-for-renewal:due-for-renewal}")
    private String topic;

    public CompletableFuture<SendResult<String, DueForRenewalEvent>> publish(String schedulerName) {
        DueForRenewalEvent event = new DueForRenewalEvent(
                UUID.randomUUID(),
                Instant.now(),
                new DueForRenewalEventBody(schedulerName)
        );

        log.info("Publishing due for renewal event eventId={} scheduler={}", event.id(), schedulerName);

        return kafkaTemplate.send(topic, schedulerName, event)
                .whenComplete((result, exception) -> {
                    if (exception != null) {
                        log.error("Failed to publish due for renewal event eventId={} scheduler={}",
                                event.id(), schedulerName, exception);
                    }
                });
    }
}
