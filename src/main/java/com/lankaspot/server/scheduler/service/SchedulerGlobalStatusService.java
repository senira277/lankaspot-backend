package com.lankaspot.server.scheduler.service;

import com.lankaspot.server.model.ApplicationProperties;
import com.lankaspot.server.repository.ApplicationPropertiesRepository;
import com.lankaspot.server.scheduler.enums.SchedulerGlobalStatus;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
@Slf4j
public class SchedulerGlobalStatusService {

    public static final String PROPERTY_NAME = "SCHEDULERS_STATUS";
    private static final long CACHE_DURATION_SECONDS = 30;

    private final ApplicationPropertiesRepository applicationPropertiesRepository;
    private volatile SchedulerGlobalStatus cachedStatus;
    private volatile Instant cachedAt;

    public SchedulerGlobalStatusService(ApplicationPropertiesRepository applicationPropertiesRepository) {
        this.applicationPropertiesRepository = applicationPropertiesRepository;
    }

    public SchedulerGlobalStatus resolveStatus() {
        Instant now = Instant.now();
        if (cachedStatus != null && cachedAt != null
                && cachedAt.plusSeconds(CACHE_DURATION_SECONDS).isAfter(now)) {
            return cachedStatus;
        }

        synchronized (this) {
            now = Instant.now();
            if (cachedStatus != null && cachedAt != null
                    && cachedAt.plusSeconds(CACHE_DURATION_SECONDS).isAfter(now)) {
                return cachedStatus;
            }

            SchedulerGlobalStatus resolved;
            try {
                ApplicationProperties property = applicationPropertiesRepository.findByKey(PROPERTY_NAME);
                if (property == null || property.getValue() == null) {
                    log.warn("Global scheduler property {} is missing; schedulers will be disabled", PROPERTY_NAME);
                    resolved = SchedulerGlobalStatus.DISABLE;
                } else {
                    resolved = switch (property.getValue().trim().toUpperCase()) {
                        case "ENABLE" -> SchedulerGlobalStatus.ENABLE;
                        case "DISABLE" -> SchedulerGlobalStatus.DISABLE;
                        default -> {
                            log.warn("Global scheduler property {} has invalid value '{}'; schedulers will be disabled",
                                    PROPERTY_NAME, property.getValue());
                            yield SchedulerGlobalStatus.DISABLE;
                        }
                    };
                }
            } catch (RuntimeException exception) {
                log.error("Unable to resolve global scheduler property {}; schedulers will be disabled",
                        PROPERTY_NAME, exception);
                resolved = SchedulerGlobalStatus.DISABLE;
            }

            cachedStatus = resolved;
            cachedAt = now;
            return resolved;
        }
    }
}

