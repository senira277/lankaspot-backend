package com.lankaspot.server.scheduler.service;

import com.lankaspot.server.scheduler.definition.SchedulerDefinition;
import com.lankaspot.server.scheduler.enums.SchedulerGlobalStatus;
import com.lankaspot.server.scheduler.enums.SchedulerStatus;
import com.lankaspot.server.scheduler.model.Scheduler;
import com.lankaspot.server.scheduler.repository.SchedulerRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;

@Service
@Slf4j
public class SchedulerExecutionService {

    private final SchedulerRepository schedulerRepository;
    private final SchedulerGlobalStatusService globalStatusService;
    private final TransactionTemplate transactionTemplate;

    public SchedulerExecutionService(
            SchedulerRepository schedulerRepository,
            SchedulerGlobalStatusService globalStatusService,
            PlatformTransactionManager transactionManager
    ) {
        this.schedulerRepository = schedulerRepository;
        this.globalStatusService = globalStatusService;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    public void execute(SchedulerDefinition definition) {
        String schedulerName = definition.getSchedulerName();
        Instant startedAt = Instant.now();

        Scheduler record = transactionTemplate.execute(status ->
                schedulerRepository.findBySchedulerName(schedulerName)
                        .orElseGet(() -> {
                            Scheduler initialized = new Scheduler();
                            initialized.setSchedulerName(schedulerName);
                            initialized.setStatus(SchedulerStatus.ENABLED);
                            return schedulerRepository.save(initialized);
                        })
        );

        SchedulerGlobalStatus globalStatus = globalStatusService.resolveStatus();
        if (globalStatus == SchedulerGlobalStatus.DISABLE
                || record.getStatus() != SchedulerStatus.ENABLED) {
            updateExecutionTimes(schedulerName, startedAt, calculateNext(definition, startedAt));
            return;
        }

        updateExecutionTimes(schedulerName, startedAt, calculateNext(definition, startedAt));

        try {
            definition.execute();
        } catch (Exception exception) {
            log.error("Scheduler {} failed to dispatch or execute its event business logic",
                    schedulerName, exception);
        }
    }

    private void updateExecutionTimes(
            String schedulerName,
            Instant startedAt,
            Instant nextExecutionTime
    ) {
        transactionTemplate.execute(status -> {
            Scheduler record = schedulerRepository.findBySchedulerName(schedulerName)
                    .orElseThrow(() -> new IllegalStateException("Scheduler record not found: " + schedulerName));
            record.setLastExecutionTime(startedAt);
            record.setNextExecutionTime(nextExecutionTime);
            schedulerRepository.save(record);
            return null;
        });
    }

    private Instant calculateNext(SchedulerDefinition definition, Instant from) {
        try {
            ZoneId zone = ZoneId.of("Asia/Colombo");

            ZonedDateTime fromDateTime = from.atZone(zone);

            ZonedDateTime next = CronExpression
                    .parse(definition.getCronExpression())
                    .next(fromDateTime);

            return next != null ? next.toInstant() : null;

        } catch (RuntimeException exception) {
            log.error("Unable to calculate next execution time for scheduler {} with cron {}",
                    definition.getSchedulerName(), definition.getCronExpression(), exception);
            return null;
        }
    }
}