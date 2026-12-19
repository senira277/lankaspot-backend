package com.lankaspot.server.repository;

import com.lankaspot.server.model.LiveAdCard;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LiveAdCardRepository extends JpaRepository<LiveAdCard, Long> {
    Optional<LiveAdCard> findByAdvertisementId(UUID advertisementId);
    void deleteByAdvertisementId(UUID advertisementId);

    @Query("""
        select card from LiveAdCard card
        where card.expiresAt >= :expiryStart
          and card.expiresAt < :expiryEnd
        order by card.id asc
        """)
    List<LiveAdCard> findRenewalNotifications(
            @Param("expiryStart") LocalDateTime expiryStart,
            @Param("expiryEnd") LocalDateTime expiryEnd
    );

    @Modifying
    @Transactional
    @Query(value = """
        UPDATE live_ad_cards card
        SET latitude = quote.latitude,
            longitude = quote.longitude
        FROM ad_quotes quote
        WHERE quote.id = CAST(card.quote_ref AS BIGINT)
          AND quote.property_location_consent = TRUE
          AND (card.latitude IS NULL OR card.longitude IS NULL)
        """, nativeQuery = true)
    int backfillConsentedCoordinates();

    @Query("""
        select c from LiveAdCard c join Advertisement a
          on a.advertisementRef = c.advertisementId
        where a.status = com.lankaspot.server.enums.AdvertisementStatus.ACTIVE
          and (c.expiresAt is null or c.expiresAt > :now)
          and (:functionalGroupId is null or c.functionalGroupId = :functionalGroupId)
          and (:categoryId is null or c.categoryId = :categoryId)
          and (:cityId is null or c.cityId = :cityId)
          and (:districtId is null or c.districtId = :districtId)
          and (:minPrice is null or c.price >= :minPrice)
          and (:maxPrice is null or c.price <= :maxPrice)
        order by a.publishedAt asc nulls last, c.advertisementId asc
        """)
    Page<LiveAdCard> search(@Param("functionalGroupId") Long functionalGroupId,
                            @Param("categoryId") Long categoryId,
                            @Param("cityId") Long cityId,
                            @Param("districtId") Long districtId,
                            @Param("minPrice") java.math.BigDecimal minPrice,
                            @Param("maxPrice") java.math.BigDecimal maxPrice,
                            @Param("now") LocalDateTime now,
                            Pageable pageable);

    @Query("""
        select c from LiveAdCard c join Advertisement a
          on a.advertisementRef = c.advertisementId
        where c.advertisementId in :advertisementIds
          and a.status = com.lankaspot.server.enums.AdvertisementStatus.ACTIVE
          and (c.expiresAt is null or c.expiresAt > :now)
          and (:functionalGroupId is null or c.functionalGroupId = :functionalGroupId)
          and (:categoryId is null or c.categoryId = :categoryId)
          and (:cityId is null or c.cityId = :cityId)
          and (:districtId is null or c.districtId = :districtId)
          and (:minPrice is null or c.price >= :minPrice)
          and (:maxPrice is null or c.price <= :maxPrice)
        """)
    List<LiveAdCard> findForTopAds(@Param("advertisementIds") Collection<UUID> advertisementIds,
                                   @Param("functionalGroupId") Long functionalGroupId,
                                   @Param("categoryId") Long categoryId,
                                   @Param("cityId") Long cityId,
                                   @Param("districtId") Long districtId,
                                   @Param("minPrice") java.math.BigDecimal minPrice,
                                   @Param("maxPrice") java.math.BigDecimal maxPrice,
                                   @Param("now") LocalDateTime now);

    @Query("""
        select c from LiveAdCard c join Advertisement a
          on a.advertisementRef = c.advertisementId
        where (:excludedIds is null or c.advertisementId not in :excludedIds)
          and a.status = com.lankaspot.server.enums.AdvertisementStatus.ACTIVE
          and (c.expiresAt is null or c.expiresAt > :now)
          and (:functionalGroupId is null or c.functionalGroupId = :functionalGroupId)
          and (:categoryId is null or c.categoryId = :categoryId)
          and (:cityId is null or c.cityId = :cityId)
          and (:districtId is null or c.districtId = :districtId)
          and (:minPrice is null or c.price >= :minPrice)
          and (:maxPrice is null or c.price <= :maxPrice)
        order by a.publishedAt asc nulls last, c.advertisementId asc
        """)
    Page<LiveAdCard> searchExcluding(@Param("excludedIds") Collection<UUID> excludedIds,
                                     @Param("functionalGroupId") Long functionalGroupId,
                                     @Param("categoryId") Long categoryId,
                                     @Param("cityId") Long cityId,
                                     @Param("districtId") Long districtId,
                                     @Param("minPrice") java.math.BigDecimal minPrice,
                                     @Param("maxPrice") java.math.BigDecimal maxPrice,
                                     @Param("now") LocalDateTime now,
                                     Pageable pageable);

    @Query(value = """
        WITH candidate_cards AS (
            SELECT c.id AS card_id,
                   a.published_at AS ad_published_at,
                   CASE
                       WHEN c.latitude IS NULL OR c.longitude IS NULL THEN NULL
                       ELSE 6371.0088 * 2.0 * ASIN(SQRT(LEAST(1.0,
                           POWER(SIN(RADIANS(CAST(c.latitude AS double precision)
                               - CAST(:lat AS double precision)) / 2.0), 2)
                           + COS(RADIANS(CAST(:lat AS double precision)))
                               * COS(RADIANS(CAST(c.latitude AS double precision)))
                               * POWER(SIN(RADIANS(CAST(c.longitude AS double precision)
                                   - CAST(:lon AS double precision)) / 2.0), 2)
                       )))
                   END AS calculated_distance_km
            FROM live_ad_cards c
            JOIN advertisements a ON a.advertisement_ref = c.advertisement_id
            WHERE a.status = 'ACTIVE'
              AND (c.expires_at IS NULL OR c.expires_at > :now)
              AND c.advertisement_id NOT IN (:excludedIds)
              AND (:functionalGroupId IS NULL OR c.functional_group_id = :functionalGroupId)
              AND (:categoryId IS NULL OR c.category_id = :categoryId)
              AND (:minPrice IS NULL OR c.price >= :minPrice)
              AND (:maxPrice IS NULL OR c.price <= :maxPrice)
              AND (c.latitude IS NULL OR c.longitude IS NULL
                   OR c.latitude BETWEEN
                       CAST(:lat AS numeric) - CAST(:distance AS numeric) / 110.574
                       AND CAST(:lat AS numeric) + CAST(:distance AS numeric) / 110.574)
        )
        SELECT c.*
        FROM candidate_cards candidate
        JOIN live_ad_cards c ON c.id = candidate.card_id
        WHERE candidate.calculated_distance_km IS NULL
           OR candidate.calculated_distance_km <= :distance
        ORDER BY CASE WHEN candidate.calculated_distance_km IS NULL THEN 1 ELSE 0 END,
                 candidate.calculated_distance_km ASC,
                 candidate.ad_published_at ASC NULLS LAST,
                 c.advertisement_id ASC
        """, countQuery = """
        WITH candidate_cards AS (
            SELECT c.id AS card_id,
                   CASE
                       WHEN c.latitude IS NULL OR c.longitude IS NULL THEN NULL
                       ELSE 6371.0088 * 2.0 * ASIN(SQRT(LEAST(1.0,
                           POWER(SIN(RADIANS(CAST(c.latitude AS double precision)
                               - CAST(:lat AS double precision)) / 2.0), 2)
                           + COS(RADIANS(CAST(:lat AS double precision)))
                               * COS(RADIANS(CAST(c.latitude AS double precision)))
                               * POWER(SIN(RADIANS(CAST(c.longitude AS double precision)
                                   - CAST(:lon AS double precision)) / 2.0), 2)
                       )))
                   END AS calculated_distance_km
            FROM live_ad_cards c
            JOIN advertisements a ON a.advertisement_ref = c.advertisement_id
            WHERE a.status = 'ACTIVE'
              AND (c.expires_at IS NULL OR c.expires_at > :now)
              AND c.advertisement_id NOT IN (:excludedIds)
              AND (:functionalGroupId IS NULL OR c.functional_group_id = :functionalGroupId)
              AND (:categoryId IS NULL OR c.category_id = :categoryId)
              AND (:minPrice IS NULL OR c.price >= :minPrice)
              AND (:maxPrice IS NULL OR c.price <= :maxPrice)
              AND (c.latitude IS NULL OR c.longitude IS NULL
                   OR c.latitude BETWEEN
                       CAST(:lat AS numeric) - CAST(:distance AS numeric) / 110.574
                       AND CAST(:lat AS numeric) + CAST(:distance AS numeric) / 110.574)
        )
        SELECT COUNT(*)
        FROM candidate_cards
        WHERE calculated_distance_km IS NULL OR calculated_distance_km <= :distance
        """, nativeQuery = true)
    Page<LiveAdCard> searchByLocation(@Param("functionalGroupId") Long functionalGroupId,
                                      @Param("categoryId") Long categoryId,
                                      @Param("minPrice") java.math.BigDecimal minPrice,
                                      @Param("maxPrice") java.math.BigDecimal maxPrice,
                                      @Param("excludedIds") Collection<UUID> excludedIds,
                                      @Param("lat") java.math.BigDecimal lat,
                                      @Param("lon") java.math.BigDecimal lon,
                                      @Param("distance") java.math.BigDecimal distance,
                                      @Param("now") LocalDateTime now,
                                      Pageable pageable);

    @Query("""
        select new com.lankaspot.server.dto.listings.ListingFeatureDTO(
          qf.adQuote.advertisementRef, f.name, qf.value, f.unit, f.icon)
        from AdQuoteFeature qf join qf.feature f
        where qf.adQuote.advertisementRef in :advertisementIds
        order by qf.adQuote.advertisementRef, f.sortOrder, f.id
        """)
    List<com.lankaspot.server.dto.listings.ListingFeatureDTO> findFeaturesByAdvertisementIds(
            @Param("advertisementIds") Collection<UUID> advertisementIds);

    @Query("""
        select new com.lankaspot.server.dto.listings.ListingTierDTO(
          qt.adQuote.advertisementRef, qt.advertisementTier.id,
          qt.advertisementTier.code, qt.createdAt, qt.advertisementTier.durationDays)
        from AdQuoteTier qt
        where qt.adQuote.advertisementRef in :advertisementIds
          and qt.advertisementTier.active = true
        order by qt.adQuote.advertisementRef, qt.advertisementTier.id
        """)
    List<com.lankaspot.server.dto.listings.ListingTierDTO> findTiersByAdvertisementIds(
            @Param("advertisementIds") Collection<UUID> advertisementIds);
}
