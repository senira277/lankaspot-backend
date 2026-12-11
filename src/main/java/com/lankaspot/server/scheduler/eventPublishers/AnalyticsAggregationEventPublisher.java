package com.lankaspot.server.scheduler.eventPublishers;

import com.lankaspot.server.scheduler.definition.SchedulerDefinition;
import com.lankaspot.server.service.kafka.AnalyticsAggregationProducer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class AnalyticsAggregationEventPublisher implements SchedulerDefinition {
    private final AnalyticsAggregationProducer analyticsAggregationProducer;

    @Override
    public String getSchedulerName() {
        return "AnalyticsAggregationEventPublisher";
    }

    @Override
    public String getCronExpression() {
        return "0 */5 * * * *";
    }

    @Override
    public void execute() {
        String schedulerName = getSchedulerName();
        analyticsAggregationProducer.publish(schedulerName)
                .whenComplete((result, exception) -> {
                    if (exception != null) {
                        log.error("Failed to dispatch analytics aggregation from scheduler {}", schedulerName, exception);
                        return;
                    }
                    log.info("Dispatched analytics aggregation from scheduler {} topic={} partition={} offset={}",
                            schedulerName,
                            result.getRecordMetadata().topic(),
                            result.getRecordMetadata().partition(),
                            result.getRecordMetadata().offset());
                });
    }
}