package com.lankaspot.server.service.admin;

import com.lankaspot.server.dto.admin.MainTree;
import com.lankaspot.server.dto.admin.quote.GetAdminQuoteWithMediaResponseData;
import com.lankaspot.server.enums.CacheInvalidationEventType;
import com.lankaspot.server.enums.EmailEventType;
import com.lankaspot.server.event.model.EmailSending.EmailEventBody;
import com.lankaspot.server.event.model.cacheInvalidation.CacheInvalidationBody;
import com.lankaspot.server.model.AdQuote;
import com.lankaspot.server.model.Advertisement;
import com.lankaspot.server.model.LiveAdCard;
import com.lankaspot.server.repository.AdvertisementRepository;
import com.lankaspot.server.repository.LiveAdCardRepository;
import com.lankaspot.server.response.LankaspotResponse;
import com.lankaspot.server.service.AdvertisementMetadataAggregationService;
import com.lankaspot.server.service.AdvertisementService;
import com.lankaspot.server.service.LiveAdCardService;
import com.lankaspot.server.service.TopAdService;
import com.lankaspot.server.service.kafka.CacheInvalidationProducer;
import com.lankaspot.server.service.kafka.EmailSendingProducer;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import java.time.format.DateTimeFormatter;
import java.util.*;


@Service
@Slf4j
@RequiredArgsConstructor
public class AdminListingService {
    private final AdvertisementRepository advertisementRepository;
    private final AdvertisementService advertisementService;
    private final CacheInvalidationProducer cacheInvalidationProducer;
    private final EmailSendingProducer emailSendingProducer;
    private final LiveAdCardService liveAdCardService;
    private final TopAdService topAdService;
    private final AdminCreateFlowService adminCreateFlowService;
    private final AdvertisementMetadataAggregationService advertisementMetadataAggregationService;
    private final LiveAdCardRepository liveAdCardRepository;
    private static final DateTimeFormatter EXPIRY_DATE_FORMAT = DateTimeFormatter.ofPattern("dd MMM yyyy");


    public LankaspotResponse<Void> sendTestEmail() {
        // Simulate a live ad card
        LiveAdCard card = liveAdCardRepository.findByAdvertisementId(UUID.fromString("4ee45f0d-b115-4783-8ecf-b488239eb53f")).orElseThrow(() -> new IllegalArgumentException("LiveAdCard not found for the given advertisementRef"));
        Map<String, Object> renewalDetails = new LinkedHashMap<>();
        renewalDetails.put("advertisementTitle", card.getTitle());
        renewalDetails.put("expirationDate", card.getExpiresAt().format(EXPIRY_DATE_FORMAT));

        Map<String, Object> emailArgs = new LinkedHashMap<>();
        emailArgs.put("renewal", renewalDetails);

        emailSendingProducer.publish(new EmailEventBody(
                EmailEventType.DUE_FOR_RENEWAL_NOTIFICATION_7_DAYS,
                UUID.fromString("4ee45f0d-b115-4783-8ecf-b488239eb53f"),
                emailArgs
        ));

        return LankaspotResponse.success(null, "Test email sent successfully");
    }

    public LankaspotResponse<UUID> invalidateAdvertisementCaches(UUID advertisementRef, boolean refresh) {
        CacheInvalidationEventType eventType = refresh
                ? CacheInvalidationEventType.ADVERTISEMENT_FEATURES_TIERS_UPDATED
                : CacheInvalidationEventType.ADVERTISEMENT_FEATURES_TIERS_DELETED;

        cacheInvalidationProducer.publish(new CacheInvalidationBody(
                eventType,
                null,
                null,
                0L,
                advertisementRef
        ));

        return LankaspotResponse.success(
                advertisementRef,
                refresh
                        ? "Advertisement feature and tier cache refresh event published"
                        : "Advertisement feature and tier cache deletion event published"
        );
    }

    public LankaspotResponse<Void> invalidateAllAdvertisementCaches() {
        cacheInvalidationProducer.publish(new CacheInvalidationBody(
                CacheInvalidationEventType.ALL_ADVERTISEMENTS_CACHE_INVALIDATED,
                null,
                null,
                0L,
                null
        ));

        return LankaspotResponse.success(
                null,
                "All advertisement cache invalidation event published"
        );
    }

    @Transactional
    public LankaspotResponse<UUID> cacheAdvertisement(UUID advertisementRef) {
        Advertisement advertisement = advertisementRepository.findByAdvertisementRef(advertisementRef)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Advertisement not found for the given reference"
                ));
        AdQuote quote = advertisementService.getQuoteByAdvertisementRef(advertisementRef);

        liveAdCardService.upsert(advertisement, quote);

        return LankaspotResponse.success(
                advertisementRef,
                "Advertisement cache refreshed"
        );
    }

    public LankaspotResponse<Void> createTopAdIfApplied(UUID advertisementRef) {

        if (advertisementRef == null) {
            throw new IllegalArgumentException("Advertisement reference cannot be null");
        }
        // Implementation for creating a top ad if the advertisement is eligible
        advertisementRepository.findByAdvertisementRef(advertisementRef)
                .ifPresent(advertisement -> {
                    if (advertisementService.isAdTopAdEligible(advertisementRef)) {
                        // Create the top ad
                        log.info("Eligibility check passed. Creating top ad for advertisementRef: {}", advertisementRef);
                        // Call the method to create the top ad
                        // You may need to implement this method in AdvertisementService
                        topAdService.createLiveTopAd(advertisement);
                    } else {
                        log.info("AdvertisementRef: {} is not eligible for top ad", advertisementRef);
                    }
                });

        return LankaspotResponse.success(
                null,
                "Top ad creation process initiated"
        );
    }

    public LankaspotResponse<MainTree> getMainTree(Long quoteRef, Authentication authentication) {
        LankaspotResponse<GetAdminQuoteWithMediaResponseData> quoteWithMediaResponse = adminCreateFlowService.getQuote(quoteRef, authentication);
        String policyId = advertisementService.getPolicyIdByQuoteId(quoteRef);
        String advertisementRef = advertisementService.getAdvertisementRefByQuoteId(quoteRef);

        MainTree mainTree = new MainTree(
                quoteWithMediaResponse.getData().quote(),
                quoteWithMediaResponse.getData().media(),
                quoteWithMediaResponse.getData().features(),
                quoteWithMediaResponse.getData().customerDetails(),
                policyId,
                advertisementRef
        );
        return LankaspotResponse.success(mainTree, "Main tree retrieved successfully");
    }

    public LankaspotResponse<Integer> aggregateAnalyticsMetadataNow() {
        int updatedRows = advertisementMetadataAggregationService.aggregateTotalsFromDaily();
        if (updatedRows > 0) {
            cacheInvalidationProducer.publish(new CacheInvalidationBody(
                    CacheInvalidationEventType.ALL_ADVERTISEMENTS_CACHE_INVALIDATED,
                    null,
                    null,
                    0L,
                    null
            ));
        }

        return LankaspotResponse.success(
                updatedRows,
                "Analytics metadata aggregation completed"
        );
    }


}
