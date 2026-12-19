package com.lankaspot.server.event.consumer;

import com.lankaspot.server.event.model.EmailSending.EmailEvent;
import com.lankaspot.server.enums.EmailEventType;
import com.lankaspot.server.service.AdvertisementService;
import com.lankaspot.server.service.email.EmailService;
import jakarta.mail.MessagingException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import java.util.Map;

@Component
@RequiredArgsConstructor
@Slf4j
public class EmailSendingConsumer {
    private final EmailService emailService;
    private final AdvertisementService advertisementService;

    public void consume(EmailEvent event){
        try {
            log.info("consuming Email Sending Event: {}", event);
            emailService.send(
                    advertisementService.getAdvertiserEmailByAdvertisementRef(event.body().advertisementRef()),
//                    "senira277@gmail.com",
                    resolveSubject(event.body().eventType()),
                    event.body().eventType(),
                    createMap(event)
            );
        } catch (MessagingException e) {
            log.error(e.getMessage(), e);
            throw new RuntimeException(e);
        }
    }

    private Map<String, Object> createMap(EmailEvent event) {
        return event.body().optionalArgs();
    }

    private String resolveSubject(EmailEventType eventType) {
        return switch (eventType) {
            case DUE_FOR_RENEWAL_NOTIFICATION_7_DAYS -> "Your LankaSpot advertisement expires in 7 days";
            case ADVERTISEMENT_PURCHASED_SUCCESS -> "Your LankaSpot advertisement is purchased successfully";
            case ADVERTISEMENT_CREATED_BY_ADMIN -> "Payment instructions for your LankaSpot advertisement";
            default -> "LankaSpot notification";
        };
    }



}
