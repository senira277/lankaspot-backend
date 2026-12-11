package com.lankaspot.server.scheduler.model;

import com.lankaspot.server.scheduler.enums.SchedulerStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(
        name = "schedulers",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_schedulers_scheduler_name",
                columnNames = "scheduler_name"
        ),
        indexes = {
                @Index(name = "idx_schedulers_status", columnList = "status"),
                @Index(name = "idx_schedulers_next_execution_time", columnList = "next_execution_time")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Scheduler {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "scheduler_name", nullable = false, updatable = false, length = 200)
    private String schedulerName;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private SchedulerStatus status;

    @Column(name = "last_execution_time")
    private Instant lastExecutionTime;

    @Column(name = "next_execution_time")
    private Instant nextExecutionTime;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
        if (status == null) {
            status = SchedulerStatus.ENABLED;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }
}