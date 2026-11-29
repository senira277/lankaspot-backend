package com.lankaspot.server.repository;

import com.lankaspot.server.model.AdQuoteTier;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface AdQuoteTierRepository extends JpaRepository<AdQuoteTier, Long> {
    List<AdQuoteTier> findByAdQuote_Id(Long quoteId);

    @Query("""
        select tier.name
        from AdQuoteTier quoteTier
        join quoteTier.adQuote quote
        join quoteTier.advertisementTier tier
        where quote.advertisementRef = :advertisementRef
        """)
    List<String> findTierNamesByAdvertisementRef(
            @Param("advertisementRef") UUID advertisementRef);

    //custom query
}
