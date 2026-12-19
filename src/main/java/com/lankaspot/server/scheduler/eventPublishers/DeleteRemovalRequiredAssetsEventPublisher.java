package com.lankaspot.server.scheduler.eventPublishers;

import com.lankaspot.server.scheduler.definition.SchedulerDefinition;
import com.lankaspot.server.scheduler.model.Scheduler;
import com.lankaspot.server.scheduler.repository.SchedulerRepository;
import com.lankaspot.server.service.kafka.DeleteRemovalRequiredAssetsProducer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class DeleteRemovalRequiredAssetsEventPublisher implements SchedulerDefinition {
    private final DeleteRemovalRequiredAssetsProducer producer;
    private final SchedulerRepository schedulerRepository;

    @Override
    public String getSchedulerName() {
        return "DeleteRemovalRequiredAssetsEventPublisher";
    }

    @Override
    public String getCronExpression() {
        return "0 0 2 * * *";
    }

//    @Override
//    public String getCronExpression() {
//        return "0 */5 * * * *";
//    }

    @Override
    public void execute() {
        String schedulerName = getSchedulerName();
        Scheduler scheduler = schedulerRepository.findBySchedulerName(schedulerName).orElseThrow();
        long lastProcessedQuoteId = readCursor(scheduler);
        log.info("Dispatching delete removal required assets from scheduler {} lastProcessedQuoteId={}",
                schedulerName, lastProcessedQuoteId);

        producer.publish(schedulerName, lastProcessedQuoteId).whenComplete((result, exception) -> {
            if (exception != null) {
                log.error("Failed to dispatch delete removal required assets from scheduler {}", schedulerName, exception);
                return;
            }
            log.info("Dispatched delete removal required assets from scheduler {} topic={} partition={} offset={}",
                    schedulerName,
                    result.getRecordMetadata().topic(),
                    result.getRecordMetadata().partition(),
                    result.getRecordMetadata().offset());
        });
    }

    private long readCursor(Scheduler scheduler) {
        try {
            Object value = scheduler.getData().get("lastProcessedQuoteId");
            return value instanceof Number n ? n.longValue() : 0L;
        } catch (Exception e) {
            return 0L; // fallback to start from the beginning
        }
    }
}
