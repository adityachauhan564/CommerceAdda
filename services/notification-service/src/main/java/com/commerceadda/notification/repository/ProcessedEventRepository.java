package com.commerceadda.notification.repository;

import com.commerceadda.notification.domain.ProcessedEventEntity;
import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProcessedEventRepository extends JpaRepository<ProcessedEventEntity, String> {

    @Modifying
    @Query(value = """
            INSERT INTO processed_events (event_id, event_type, consumer_group, processed_at)
            VALUES (:eventId, :eventType, :consumerGroup, :processedAt)
            ON CONFLICT (event_id) DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(
            @Param("eventId") String eventId,
            @Param("eventType") String eventType,
            @Param("consumerGroup") String consumerGroup,
            @Param("processedAt") Instant processedAt
    );
}
