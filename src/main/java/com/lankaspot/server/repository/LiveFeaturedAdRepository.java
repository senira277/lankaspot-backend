package com.lankaspot.server.repository;

import com.lankaspot.server.enums.LiveFeaturedAdStatus;
import com.lankaspot.server.model.LiveFeaturedAd;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LiveFeaturedAdRepository extends JpaRepository<LiveFeaturedAd, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select featured from LiveFeaturedAd featured where featured.quote.id = :quoteRef")
    Optional<LiveFeaturedAd> findByQuoteRefForUpdate(@Param("quoteRef") Long quoteRef);

    @Query("""
            select count(featured) from LiveFeaturedAd featured
            where featured.quote.id <> :quoteRef
              and ((featured.status = :active and featured.expireAt > :now)
                or (featured.status = :reserved and featured.reserveLockExpireAt > :now))
            """)
    long countOccupiedExcludingQuote(
            @Param("quoteRef") Long quoteRef,
            @Param("active") LiveFeaturedAdStatus active,
            @Param("reserved") LiveFeaturedAdStatus reserved,
            @Param("now") LocalDateTime now);

    @Query("""
            select featured from LiveFeaturedAd featured
            join fetch featured.advertisement
            where featured.status = :status
              and featured.expireAt > :now
            order by featured.createdAt asc
            """)
    List<LiveFeaturedAd> findActiveForListings(
            @Param("status") LiveFeaturedAdStatus status,
            @Param("now") LocalDateTime now);

    Optional<LiveFeaturedAd> findByAdvertisement_AdvertisementRefAndStatus(
            UUID advertisementRef,
            LiveFeaturedAdStatus status);
}
