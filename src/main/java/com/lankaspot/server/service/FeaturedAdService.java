package com.lankaspot.server.service;

import com.lankaspot.server.enums.CacheInvalidationEventType;
import com.lankaspot.server.enums.LiveFeaturedAdStatus;
import com.lankaspot.server.event.model.cacheInvalidation.CacheInvalidationBody;
import com.lankaspot.server.exception.BadRequestException;
import com.lankaspot.server.model.AdQuote;
import com.lankaspot.server.model.Advertisement;
import com.lankaspot.server.model.AdvertisementTier;
import com.lankaspot.server.model.ApplicationProperties;
import com.lankaspot.server.model.LiveFeaturedAd;
import com.lankaspot.server.repository.ApplicationPropertiesRepository;
import com.lankaspot.server.repository.LiveFeaturedAdRepository;
import com.lankaspot.server.service.kafka.CacheInvalidationProducer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
public class FeaturedAdService {
    private static final String CAPACITY_PROPERTY = "MAX_ACTIVE_FEATURED_ADS";
    private static final int DEFAULT_MAX_ACTIVE = 5;
    private static final Duration RESERVATION_DURATION = Duration.ofHours(1);

    private final LiveFeaturedAdRepository liveFeaturedAdRepository;
    private final ApplicationPropertiesRepository applicationPropertiesRepository;
    private final PropertyService propertyService;
    private final CacheInvalidationProducer cacheInvalidationProducer;

    public static boolean isFeaturedTier(AdvertisementTier tier) {
        return tier != null && ("FEATURED".equalsIgnoreCase(tier.getCode())
                || "FEATURED".equalsIgnoreCase(tier.getName()));
    }

    public static boolean hasFeaturedTier(List<AdvertisementTier> tiers) {
        return tiers.stream().anyMatch(FeaturedAdService::isFeaturedTier);
    }

    @Transactional
    public void reserveForQuote(AdQuote quote, boolean featuredSelected) {
        Long quoteRef = quote.getId();
        LocalDateTime now = LocalDateTime.now();
        LiveFeaturedAd reservation = liveFeaturedAdRepository.findByQuoteRefForUpdate(quoteRef)
                .orElse(null);

        if (!featuredSelected) {
            return;
        }

        int maxActive = configuredCapacity();
        if (maxActive <= 0 || liveFeaturedAdRepository.countOccupiedExcludingQuote(
                quoteRef, LiveFeaturedAdStatus.ACTIVE, LiveFeaturedAdStatus.RESERVED, now) >= maxActive) {
            throw new BadRequestException("FEATURED_AD_SLOTS_FULL", "No featured advertisement slots are currently available");
        }

        if (reservation == null) {
            reservation = new LiveFeaturedAd();
            reservation.setQuote(quote);
        }
        reservation.setStatus(LiveFeaturedAdStatus.RESERVED);
        reservation.setReserveLockExpireAt(now.plus(RESERVATION_DURATION));
        liveFeaturedAdRepository.save(reservation);
    }

    @Transactional
    public void activateForPurchase(Advertisement advertisement, AdQuote quote, AdvertisementTier featuredTier) {
        if (!isFeaturedTier(featuredTier)) {
            return;
        }

        LocalDateTime now = LocalDateTime.now();
        LiveFeaturedAd featuredAd = liveFeaturedAdRepository.findByQuoteRefForUpdate(quote.getId())
                .orElseGet(LiveFeaturedAd::new);
        featuredAd.setQuote(quote);
        featuredAd.setAdvertisement(advertisement);
        featuredAd.setStatus(LiveFeaturedAdStatus.ACTIVE);
        featuredAd.setReserveLockExpireAt(null);
        int durationDays = featuredTier.getDurationDays() == null
                ? 0
                : Math.max(0, featuredTier.getDurationDays());
        featuredAd.setExpireAt(now.plusDays(durationDays));
        liveFeaturedAdRepository.save(featuredAd);
        publishFeaturedAdUpdated(advertisement);
        log.info("Activated featured placement for advertisementRef={}", advertisement.getAdvertisementRef());
    }

    private int configuredCapacity() {
        try {
            ApplicationProperties property = applicationPropertiesRepository.findByKeyForUpdate(CAPACITY_PROPERTY);
            String configured = property == null ? propertyService.getValue(CAPACITY_PROPERTY) : property.getValue();
            if (configured != null) {
                return Math.max(0, Integer.parseInt(configured.trim()));
            }
        } catch (Exception exception) {
            log.warn("Could not read {} capacity; using default {}", CAPACITY_PROPERTY, DEFAULT_MAX_ACTIVE, exception);
        }
        return DEFAULT_MAX_ACTIVE;
    }

    private void publishFeaturedAdUpdated(Advertisement advertisement) {
        CacheInvalidationBody body = new CacheInvalidationBody(
                CacheInvalidationEventType.FEATURED_AD_UPDATED,
                null,
                null,
                0L,
                advertisement.getAdvertisementRef());
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    cacheInvalidationProducer.publish(body);
                }
            });
        } else {
            cacheInvalidationProducer.publish(body);
        }
    }
}


