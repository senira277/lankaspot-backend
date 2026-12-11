package com.lankaspot.server.service;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class AdvertisementMetadataAggregationService {
    private final EntityManager entityManager;

    @Transactional
    public int aggregateTotalsFromDaily() {
        String sql = """
                INSERT INTO advertisement_metadata(
                    advertisement_ref,
                    total_views,
                    total_unique_views,
                    total_contact_retrievals,
                    total_engagement_time,
                    last_updated_at,
                    created_at
                )
                SELECT
                    a.advertisement_ref,
                    SUM(d.total_views) AS total_views,
                    SUM(d.unique_views) AS total_unique_views,
                    SUM(d.contact_retrievals) AS total_contact_retrievals,
                    SUM(d.engaged_seconds) AS total_engagement_time,
                    NOW() AS last_updated_at,
                    NOW() AS created_at
                FROM advertisement_analytics_daily d
                INNER JOIN advertisements a ON a.id = d.advertisement_id
                GROUP BY a.advertisement_ref
                ON CONFLICT (advertisement_ref) DO UPDATE SET
                    total_views = EXCLUDED.total_views,
                    total_unique_views = EXCLUDED.total_unique_views,
                    total_contact_retrievals = EXCLUDED.total_contact_retrievals,
                    total_engagement_time = EXCLUDED.total_engagement_time,
                    last_updated_at = NOW()
                """;

        int updatedRows = entityManager.createNativeQuery(sql).executeUpdate();
        log.info("Advertisement metadata aggregation completed updatedRows={}", updatedRows);
        return updatedRows;
    }
}

