package com.lankaspot.server.service.kafka;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lankaspot.server.dto.admin.DeadLetterEventResponseData;
import com.lankaspot.server.dto.admin.DeadLetterRetryResponseData;
import com.lankaspot.server.dto.analytics.AnalyticsEventMessage;
import com.lankaspot.server.event.model.EmailSending.EmailEvent;
import com.lankaspot.server.event.model.EmailSending.EmailEventBody;
import com.lankaspot.server.event.model.analyticsAggregation.AnalyticsAggregationEvent;
import com.lankaspot.server.event.model.analyticsAggregation.AnalyticsAggregationEventBody;
import com.lankaspot.server.event.model.cacheInvalidation.CacheInvalidationBody;
import com.lankaspot.server.event.model.cacheInvalidation.CacheInvalidationEvent;
import com.lankaspot.server.event.model.deleteRemovalRequiredAssets.DeleteRemovalRequiredAssetsEvent;
import com.lankaspot.server.event.model.deleteRemovalRequiredAssets.DeleteRemovalRequiredAssetsEventBody;
import com.lankaspot.server.event.model.dueForRenewal.DueForRenewalEvent;
import com.lankaspot.server.event.model.dueForRenewal.DueForRenewalEventBody;
import com.lankaspot.server.event.model.notification.NotificationEvent;
import com.lankaspot.server.event.model.notification.NotificationEventBody;
import com.lankaspot.server.exception.BadRequestException;
import com.lankaspot.server.exception.DeadLetterEventNotFoundException;
import com.lankaspot.server.exception.DeadLetterPublishException;
import com.lankaspot.server.model.DeadLetterEvent;
import com.lankaspot.server.repository.DeadLetterEventRepository;
import com.lankaspot.server.response.LankaspotResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Service
@RequiredArgsConstructor
@Slf4j
public class DeadLetterAdminService {
    private static final long PUBLISH_ACK_TIMEOUT_SECONDS = 15;

    private final DeadLetterEventRepository repository;
    private final ObjectMapper objectMapper;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    @Value("${lankaspot.kafka.topics.email-sending:email-sending}")
    private String emailTopic;
    @Value("${lankaspot.kafka.topics.notification:notification}")
    private String notificationTopic;
    @Value("${lankaspot.kafka.topics.cache-invalidation:cache-invalidation}")
    private String cacheTopic;
    @Value("${lankaspot.kafka.topics.analytics-events:analytics-events}")
    private String analyticsTopic;
    @Value("${lankaspot.kafka.topics.analytics-aggregation:analytics-aggregation}")
    private String analyticsAggregationTopic;
    @Value("${lankaspot.kafka.topics.due-for-renewal:due-for-renewal}")
    private String dueForRenewalTopic;
    @Value("${lankaspot.kafka.topics.delete-removal-required-assets:delete-removal-required-assets}")
    private String deleteAssetsTopic;

    @Transactional(readOnly = true)
    public LankaspotResponse<DeadLetterEventResponseData> get(UUID id) {
        DeadLetterEvent event = repository.findById(id).orElseThrow(() -> new DeadLetterEventNotFoundException(id));
        return LankaspotResponse.success(toResponse(event), "Dead-letter event retrieved");
    }

    @Transactional
    public LankaspotResponse<DeadLetterRetryResponseData> retry(UUID id) {
        DeadLetterEvent event = repository.findByIdForUpdate(id).orElseThrow(() -> new DeadLetterEventNotFoundException(id));
        ReplayMessage replay = reconstruct(event);
        try {
            SendResult<String, Object> result = kafkaTemplate.send(replay.topic(), replay.key(), replay.event())
                    .get(PUBLISH_ACK_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            repository.delete(event);
            log.info("Dead-letter event republished and removed. deadLetterId={}, newEventId={}, topic={}, partition={}, offset={}",
                    id, replay.eventId(), replay.topic(), result.getRecordMetadata().partition(), result.getRecordMetadata().offset());
            return LankaspotResponse.success(
                    new DeadLetterRetryResponseData(id, replay.eventId(), replay.topic(), replay.publishedAt()),
                    "Dead-letter event republished"
            );
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new DeadLetterPublishException("Interrupted while waiting for Kafka to acknowledge the retry", e);
        } catch (ExecutionException | TimeoutException e) {
            throw new DeadLetterPublishException("Kafka did not acknowledge the retry; the dead-letter record was retained", e);
        }
    }

    private ReplayMessage reconstruct(DeadLetterEvent deadLetter) {
        String topic = normalizeTopic(deadLetter.getOriginalTopic());
        try {
            JsonNode root = objectMapper.readTree(deadLetter.getPayload());
            UUID newEventId = UUID.randomUUID();
            Instant publishedAt = Instant.now();

            if (matches(topic, emailTopic)) {
                EmailEventBody body = body(root, EmailEventBody.class);
                return new ReplayMessage(emailTopic, String.valueOf(body.advertisementRef()),
                        new EmailEvent(newEventId, publishedAt, body), newEventId, publishedAt);
            }
            if (matches(topic, notificationTopic)) {
                NotificationEventBody body = body(root, NotificationEventBody.class);
                String key = String.valueOf(body.notification().getRecipientId());
                return new ReplayMessage(notificationTopic, key,
                        new NotificationEvent(newEventId, publishedAt, body), newEventId, publishedAt);
            }
            if (matches(topic, cacheTopic)) {
                CacheInvalidationBody body = body(root, CacheInvalidationBody.class);
                String key = body.advertisementRef() != null ? body.advertisementRef().toString() : String.valueOf(body.quoteId());
                return new ReplayMessage(cacheTopic, key,
                        new CacheInvalidationEvent(newEventId, publishedAt, body), newEventId, publishedAt);
            }
            if (matches(topic, analyticsTopic)) {
                AnalyticsEventMessage old = objectMapper.treeToValue(root, AnalyticsEventMessage.class);
                AnalyticsEventMessage event = new AnalyticsEventMessage(newEventId, old.advertisementId(), old.eventType(),
                        old.visitorKeyHash(), old.sessionId(), old.occurredAt(), old.durationSeconds());
                return new ReplayMessage(analyticsTopic, String.valueOf(event.advertisementId()), event, newEventId, publishedAt);
            }
            if (matches(topic, analyticsAggregationTopic)) {
                AnalyticsAggregationEventBody body = body(root, AnalyticsAggregationEventBody.class);
                return new ReplayMessage(analyticsAggregationTopic, body.schedulerName(),
                        new AnalyticsAggregationEvent(newEventId, publishedAt, body), newEventId, publishedAt);
            }
            if (matches(topic, dueForRenewalTopic)) {
                DueForRenewalEventBody body = body(root, DueForRenewalEventBody.class);
                return new ReplayMessage(dueForRenewalTopic, body.schedulerName(),
                        new DueForRenewalEvent(newEventId, publishedAt, body), newEventId, publishedAt);
            }
            if (matches(topic, deleteAssetsTopic)) {
                DeleteRemovalRequiredAssetsEventBody body = body(root, DeleteRemovalRequiredAssetsEventBody.class);
                return new ReplayMessage(deleteAssetsTopic, body.schedulerName(),
                        new DeleteRemovalRequiredAssetsEvent(newEventId, publishedAt, body), newEventId, publishedAt);
            }
            throw new BadRequestException("UNSUPPORTED_DEAD_LETTER_TOPIC", "No retry publisher is configured for original topic: " + deadLetter.getOriginalTopic());
        } catch (JsonProcessingException | NullPointerException | IllegalArgumentException e) {
            throw new BadRequestException("INVALID_DEAD_LETTER_PAYLOAD", "Dead-letter payload is invalid for topic: " + deadLetter.getOriginalTopic());
        }
    }

    private <T> T body(JsonNode root, Class<T> bodyType) throws JsonProcessingException {
        JsonNode body = root.get("body");
        if (body == null || body.isNull()) throw new IllegalArgumentException("Missing event body");
        return objectMapper.treeToValue(body, bodyType);
    }

    private String normalizeTopic(String topic) {
        if (topic == null) return "";
        String normalized = topic.trim();
        int retryIndex = normalized.indexOf("-retry-");
        if (retryIndex >= 0) normalized = normalized.substring(0, retryIndex);
        if (normalized.endsWith("-dlt")) normalized = normalized.substring(0, normalized.length() - 4);
        return normalized;
    }

    private boolean matches(String originalTopic, String configuredTopic) {
        return configuredTopic != null && originalTopic.equals(configuredTopic.trim());
    }

    private DeadLetterEventResponseData toResponse(DeadLetterEvent event) {
        return new DeadLetterEventResponseData(event.getId(), event.getEventId(), event.getOriginalTopic(),
                event.getConsumerGroup(), event.getPartitionNumber(), event.getOffsetNumber(), event.getPayload(),
                event.getExceptionClass(), event.getExceptionMessage(), event.getFailedAt(), event.getStatus());
    }

    private record ReplayMessage(String topic, String key, Object event, UUID eventId, Instant publishedAt) {
    }
}
