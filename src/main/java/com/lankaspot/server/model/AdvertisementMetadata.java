package com.lankaspot.server.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "advertisement_metadata")
@Getter
@Setter
@NoArgsConstructor
public class AdvertisementMetadata {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "advertisement_ref", nullable = false, unique = true)
    private UUID advertisementRef;

    @Column(name = "total_views", nullable = false)
    private long totalViews;

    @Column(name = "total_unique_views", nullable = false)
    private long totalUniqueViews;

    @Column(name = "total_contact_retrievals", nullable = false)
    private long totalContactRetrievals;

    @Column(name = "total_engagement_time", nullable = false)
    private long totalEngagementTime;

    @Column(name = "last_updated_at", nullable = false)
    private Instant lastUpdatedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}

