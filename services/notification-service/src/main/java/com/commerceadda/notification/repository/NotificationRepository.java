package com.commerceadda.notification.repository;

import com.commerceadda.notification.domain.NotificationChannel;
import com.commerceadda.notification.domain.NotificationEntity;
import com.commerceadda.notification.domain.NotificationStatus;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationRepository
        extends JpaRepository<NotificationEntity, UUID>, JpaSpecificationExecutor<NotificationEntity> {

    Optional<NotificationEntity> findByEventIdAndChannel(String eventId, NotificationChannel channel);

    Page<NotificationEntity> findByUserIdAndChannelAndStatusOrderByCreatedAtDesc(
            UUID userId,
            NotificationChannel channel,
            NotificationStatus status,
            Pageable pageable
    );

    Page<NotificationEntity> findByUserIdAndChannelAndStatusAndReadAtIsNullOrderByCreatedAtDesc(
            UUID userId,
            NotificationChannel channel,
            NotificationStatus status,
            Pageable pageable
    );

    long countByUserIdAndChannelAndStatusAndReadAtIsNull(
            UUID userId,
            NotificationChannel channel,
            NotificationStatus status
    );

    @Modifying
    @Query("""
            UPDATE NotificationEntity n
            SET n.readAt = :readAt
            WHERE n.userId = :userId
              AND n.channel = :channel
              AND n.status = :status
              AND n.readAt IS NULL
            """)
    int markAllAsRead(
            @Param("userId") UUID userId,
            @Param("channel") NotificationChannel channel,
            @Param("status") NotificationStatus status,
            @Param("readAt") Instant readAt
    );
}
