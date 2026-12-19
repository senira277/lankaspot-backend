package com.lankaspot.server.event.consumer;

import com.lankaspot.server.event.model.dueForRenewal.DueForRenewalEvent;
import com.lankaspot.server.scheduler.service.renewals.DueForRenewalNotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@RequiredArgsConstructor
public class DueForRenewalConsumer {
    private final DueForRenewalNotificationService dueForRenewalNotificationService;

    public void consume(DueForRenewalEvent event) {
        dueForRenewalNotificationService.sevenDaysNotification();
        log.info("Due for renewal event consumed successfully : {}", event);
    }
}
