package com.lankaspot.server.scheduler.orchestrator;

import com.lankaspot.server.scheduler.definition.SchedulerDefinition;
import com.lankaspot.server.scheduler.enums.SchedulerStatus;
import com.lankaspot.server.scheduler.model.Scheduler;
import com.lankaspot.server.scheduler.repository.SchedulerRepository;
import com.lankaspot.server.scheduler.service.SchedulerExecutionService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.scheduling.support.CronTrigger;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

@Component
@Slf4j
public class SchedulerOrchestrator {

    private final List<SchedulerDefinition> definitions;
    private final SchedulerExecutionService executionService;
    private final SchedulerRepository schedulerRepository;
    private final TaskScheduler taskScheduler;
    private final TransactionTemplate transactionTemplate;

    public SchedulerOrchestrator(
            List<SchedulerDefinition> definitions,
            SchedulerExecutionService executionService,
            SchedulerRepository schedulerRepository,
            @Qualifier("lankaspotTaskScheduler") TaskScheduler taskScheduler,
            PlatformTransactionManager transactionManager
    ) {
        this.definitions = definitions;
        this.executionService = executionService;
        this.schedulerRepository = schedulerRepository;
        this.taskScheduler = taskScheduler;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void initializeAndRegisterSchedulers() {
        Map<String, SchedulerDefinition> registered = new LinkedHashMap<>();

        for (SchedulerDefinition definition : definitions) {
            try {
                if (definition.getSchedulerName() == null || definition.getSchedulerName().isBlank()) {
                    log.error("Scheduler definition {} has no scheduler name", definition.getClass().getName());
                    continue;
                }

                String name = definition.getSchedulerName().trim();
                if (registered.putIfAbsent(name, definition) != null) {
                    log.error("Duplicate scheduler name '{}' found; scheduler will not be registered twice", name);
                    continue;
                }

                CronExpression cron = validateAndParse(name, definition.getCronExpression());
                if (cron == null) {
                    continue;
                }
                ZoneId zone = ZoneId.of("Asia/Colombo");
                ZonedDateTime now = ZonedDateTime.now();
                ZonedDateTime next = cron.next(now);

                initializeRecord(name, next != null ? next.toInstant() : null);

                SchedulerDefinition stableDefinition = definition;

                taskScheduler.schedule(
                        () -> execute(name, stableDefinition),
                        new CronTrigger(
                                definition.getCronExpression(),
                                TimeZone.getTimeZone("Asia/Colombo")
                        )
                );

                log.info("Registered scheduler name={} cron={} nextExecutionTime={}",
                        name, definition.getCronExpression(), next);

            } catch (RuntimeException exception) {
                log.error("Failed to register scheduler definition {}",
                        definition.getClass().getName(), exception);
            }
        }
    }
    public void execute(String schedulerName, SchedulerDefinition definition) {
        try {
            executionService.execute(definition);
        } catch (RuntimeException exception) {
            log.error("Unexpected orchestrator failure while executing scheduler {}", schedulerName, exception);
        }
    }

    private CronExpression validateAndParse(String schedulerName, String cronExpression) {
        if (cronExpression == null || cronExpression.isBlank()) {
            log.error("Scheduler {} has no cron expression", schedulerName);
            return null;
        }
        try {
            return CronExpression.parse(cronExpression);
        } catch (RuntimeException exception) {
            log.error("Scheduler {} has invalid cron expression '{}'",
                    schedulerName, cronExpression, exception);
            return null;
        }
    }

    private void initializeRecord(String schedulerName, Instant nextExecutionTime) {
        transactionTemplate.execute(status -> {
            Scheduler record = schedulerRepository.findBySchedulerName(schedulerName).orElseGet(() -> {
                Scheduler created = new Scheduler();
                created.setSchedulerName(schedulerName);
                created.setStatus(SchedulerStatus.ENABLED);
                return created;
            });

            record.setNextExecutionTime(nextExecutionTime);
            schedulerRepository.save(record);
            return null;
        });
    }
}

