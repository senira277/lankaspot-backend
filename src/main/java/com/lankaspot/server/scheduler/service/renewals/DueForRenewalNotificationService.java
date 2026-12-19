package com.lankaspot.server.scheduler.service.renewals;

import com.lankaspot.server.enums.EmailEventType;
import com.lankaspot.server.event.model.EmailSending.EmailEventBody;
import com.lankaspot.server.model.LiveAdCard;
import com.lankaspot.server.repository.LiveAdCardRepository;
import com.lankaspot.server.service.kafka.EmailSendingProducer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class DueForRenewalNotificationService {
    private static final ZoneId SCHEDULER_ZONE = ZoneId.of("Asia/Colombo");
    private static final DateTimeFormatter EXPIRY_DATE_FORMAT = DateTimeFormatter.ofPattern("dd MMM yyyy");

    private final LiveAdCardRepository liveAdCardRepository;
    private final EmailSendingProducer emailSendingProducer;

    public void sevenDaysNotification() {
        LocalDate expiryDate = LocalDate.now(SCHEDULER_ZONE).plusDays(7);
        List<LiveAdCard> cards = liveAdCardRepository.findRenewalNotifications(
                expiryDate.atStartOfDay(),
                expiryDate.plusDays(1).atStartOfDay()
        );

        for (LiveAdCard card : cards) {
            Map<String, Object> renewalDetails = new LinkedHashMap<>();
            renewalDetails.put("advertisementTitle", card.getTitle());
            renewalDetails.put("expirationDate", card.getExpiresAt().format(EXPIRY_DATE_FORMAT));

            Map<String, Object> emailArgs = new LinkedHashMap<>();
            emailArgs.put("renewal", renewalDetails);

            emailSendingProducer.publish(new EmailEventBody(
                    EmailEventType.DUE_FOR_RENEWAL_NOTIFICATION_7_DAYS,
                    card.getAdvertisementId(),
                    emailArgs
            )).join();

            log.info("Queued seven-day renewal email. advertisementRef={} liveAdId={} expiresAt={}",
                    card.getAdvertisementId(), card.getId(), card.getExpiresAt());
        }

        log.info("Processed seven-day renewal notifications. count={} expiryDate={}", cards.size(), expiryDate);
    }
}
