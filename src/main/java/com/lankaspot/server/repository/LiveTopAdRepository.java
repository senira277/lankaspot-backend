package com.lankaspot.server.repository;

import com.lankaspot.server.enums.LiveTopAdStatus;
import com.lankaspot.server.model.Category;
import com.lankaspot.server.model.LiveTopAd;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LiveTopAdRepository extends JpaRepository<LiveTopAd, Long> {
    long countByCategoryAndStatusNot(Category category, LiveTopAdStatus status);

    @EntityGraph(attributePaths = {"advertisement"})
    List<LiveTopAd> findByStatusAndExpireAtAfterOrderByCreatedAtAsc(
            LiveTopAdStatus status,
            LocalDateTime now
    );

    @Query("""
        select topAd from LiveTopAd topAd
        join fetch topAd.category
        join fetch topAd.advertisement
        where topAd.status = :status
          and topAd.expireAt > :now
        order by topAd.createdAt asc
        """)
    List<LiveTopAd> findActiveForListings(
            @Param("status") LiveTopAdStatus status,
            @Param("now") LocalDateTime now
    );

    List<LiveTopAd> findByStatusAndExpireAtLessThanEqual(
            LiveTopAdStatus status,
            LocalDateTime now
    );

    long countByCategoryAndStatusAndExpireAtAfter(
            Category category,
            LiveTopAdStatus status,
            LocalDateTime now
    );

    Optional<LiveTopAd> findByAdvertisement_AdvertisementRefAndStatus(
            UUID advertisementRef,
            LiveTopAdStatus status
    );
}
