package com.lankaspot.server.scheduler.eventPublishers;

import com.lankaspot.server.scheduler.definition.SchedulerDefinition;
import com.lankaspot.server.service.kafka.DueForRenewalProducer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class DueForRenewalEventPublisher implements SchedulerDefinition {
    private final DueForRenewalProducer producer;

    @Override
    public String getSchedulerName() {
        return "DueForRenewalEventPublisher";
    }

    @Override
    public String getCronExpression() {
        return "0 0 2 * * *";
    }

    @Override
    public void execute() {
        String schedulerName = getSchedulerName();
        producer.publish(schedulerName).whenComplete((result, exception) -> {
            if (exception != null) {
                log.error("Failed to dispatch due for renewal from scheduler {}", schedulerName, exception);
                return;
            }
            log.info("Dispatched due for renewal from scheduler {} topic={} partition={} offset={}",
                    schedulerName,
                    result.getRecordMetadata().topic(),
                    result.getRecordMetadata().partition(),
                    result.getRecordMetadata().offset());
        });
    }
}
