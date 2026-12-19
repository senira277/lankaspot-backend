package com.lankaspot.server.repository;

import com.lankaspot.server.model.DeadLetterEvent;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface DeadLetterEventRepository extends JpaRepository<DeadLetterEvent, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select event from DeadLetterEvent event where event.id = :id")
    java.util.Optional<DeadLetterEvent> findByIdForUpdate(@Param("id") UUID id);

    boolean existsByOriginalTopicAndConsumerGroupAndPartitionNumberAndOffsetNumber(
            String originalTopic,
            String consumerGroup,
            Integer partitionNumber,
            Long offsetNumber
    );
}
