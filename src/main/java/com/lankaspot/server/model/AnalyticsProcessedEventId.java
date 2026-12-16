package com.lankaspot.server.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Entity
@Table(name = "analytics_processed_event_ids")
@Getter
@Setter
@NoArgsConstructor
public class AnalyticsProcessedEventId {
    @Id
    @Column(name = "event_id", nullable = false)
    private UUID eventId;
}
