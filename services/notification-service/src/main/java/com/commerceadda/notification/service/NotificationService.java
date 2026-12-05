package com.commerceadda.notification.service;

import com.commerceadda.notification.domain.NotificationCategory;
import com.commerceadda.notification.domain.NotificationChannel;
import com.commerceadda.notification.domain.NotificationEntity;
import com.commerceadda.notification.domain.NotificationPreferenceEntity;
import com.commerceadda.notification.domain.NotificationStatus;
import com.commerceadda.notification.exception.ApiException;
import com.commerceadda.notification.repository.NotificationPreferenceRepository;
import com.commerceadda.notification.repository.NotificationRepository;
import com.commerceadda.notification.repository.ProcessedEventRepository;
import com.commerceadda.notification.security.AuthenticatedUser;
import com.commerceadda.notification.web.dto.NotificationDtos.AdminSendNotificationRequest;
import com.commerceadda.notification.web.dto.NotificationDtos.MarkAllReadResponse;
import com.commerceadda.notification.web.dto.NotificationDtos.NotificationPreferenceResponse;
import com.commerceadda.notification.web.dto.NotificationDtos.NotificationResponse;
import com.commerceadda.notification.web.dto.NotificationDtos.PageResponse;
import com.commerceadda.notification.web.dto.NotificationDtos.UnreadCountResponse;
import com.commerceadda.notification.web.dto.NotificationDtos.UpdatePreferenceRequest;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class NotificationService {

    public static final String CONSUMER_GROUP = "notification-service";

    private final NotificationRepository notificationRepository;
    private final NotificationPreferenceRepository preferenceRepository;
    private final ProcessedEventRepository processedEventRepository;
    private final EmailSender emailSender;
    private final TransactionTemplate writeTx;
    private final Counter inAppSentCounter;
    private final Counter emailSentCounter;
    private final Counter emailFailedCounter;

    public NotificationService(
            NotificationRepository notificationRepository,
            NotificationPreferenceRepository preferenceRepository,
            ProcessedEventRepository processedEventRepository,
            EmailSender emailSender,
            PlatformTransactionManager transactionManager,
            MeterRegistry meterRegistry
    ) {
        this.notificationRepository = notificationRepository;
        this.preferenceRepository = preferenceRepository;
        this.processedEventRepository = processedEventRepository;
        this.emailSender = emailSender;
        this.writeTx = new TransactionTemplate(transactionManager);
        this.inAppSentCounter = Counter.builder("commerceadda.notification.sent.total")
                .tag("channel", NotificationChannel.IN_APP.name())
                .register(meterRegistry);
        this.emailSentCounter = Counter.builder("commerceadda.notification.sent.total")
                .tag("channel", NotificationChannel.EMAIL.name())
                .register(meterRegistry);
        this.emailFailedCounter = Counter.builder("commerceadda.notification.failed.total")
                .tag("channel", NotificationChannel.EMAIL.name())
                .register(meterRegistry);
    }

    public record DispatchCommand(
            String eventId,
            String eventType,
            UUID userId,
            UUID orderId,
            NotificationCategory category,
            String template,
            String title,
            String message,
            String recipientEmail,
            String correlationId
    ) {
    }

    public record DispatchResult(boolean duplicate, List<NotificationResponse> notifications) {
    }

    /**
     * Dispatches IN_APP and EMAIL notifications idempotently according to user preferences.
     * On email delivery failure, throws when rethrowOnEmailFailure is true so Kafka retries/DLQ
     * engage cleanly without duplicating the already-persisted IN_APP record.
     */
    public DispatchResult dispatch(DispatchCommand cmd, boolean rethrowOnEmailFailure) {
        if (cmd.eventId() != null && processedEventRepository.existsById(cmd.eventId())) {
            return new DispatchResult(true, List.of());
        }

        PrepareOutcome prepared = writeTx.execute(status -> prepareNotifications(cmd));
        if (prepared == null) {
            return new DispatchResult(true, List.of());
        }
        if (prepared.duplicate()) {
            return new DispatchResult(true, List.of());
        }

        List<NotificationEntity> results = new ArrayList<>();
        if (prepared.inApp() != null) {
            results.add(prepared.inApp());
        }

        if (prepared.emailPending() != null) {
            NotificationEntity emailEntity = prepared.emailPending();
            try {
                emailSender.send(
                        emailEntity.getId(),
                        emailEntity.getRecipientEmail(),
                        emailEntity.getTitle(),
                        emailEntity.getMessage()
                );
                NotificationEntity updated = writeTx.execute(status -> {
                    NotificationEntity current = notificationRepository.findById(emailEntity.getId()).orElse(emailEntity);
                    current.markSent(Instant.now());
                    NotificationEntity saved = notificationRepository.save(current);
                    recordProcessedEventIfPresent(cmd);
                    return saved;
                });
                emailSentCounter.increment();
                results.add(updated != null ? updated : emailEntity);
            } catch (RuntimeException ex) {
                emailFailedCounter.increment();
                NotificationEntity failed = writeTx.execute(status -> {
                    NotificationEntity current = notificationRepository.findById(emailEntity.getId()).orElse(emailEntity);
                    current.markFailed(truncate(ex.getMessage(), 500));
                    return notificationRepository.save(current);
                });
                if (rethrowOnEmailFailure) {
                    throw ex;
                }
                results.add(failed != null ? failed : emailEntity);
            }
        } else if (cmd.eventId() != null) {
            writeTx.executeWithoutResult(status -> recordProcessedEventIfPresent(cmd));
        }

        return new DispatchResult(false, results.stream().map(NotificationResponse::from).toList());
    }

    public List<NotificationResponse> sendAdminNotification(AdminSendNotificationRequest request, String correlationId) {
        DispatchCommand cmd = new DispatchCommand(
                null,
                "notification.admin.triggered",
                request.userId(),
                request.orderId(),
                request.category(),
                request.template().trim(),
                request.title().trim(),
                request.message().trim(),
                request.recipientEmail(),
                correlationId
        );
        return dispatch(cmd, false).notifications();
    }

    public PageResponse<NotificationResponse> listMyNotifications(
            UUID userId,
            boolean unreadOnly,
            int page,
            int size
    ) {
        Pageable pageable = PageRequest.of(Math.max(0, page), clampPageSize(size));
        Page<NotificationEntity> result = unreadOnly
                ? notificationRepository.findByUserIdAndChannelAndStatusAndReadAtIsNullOrderByCreatedAtDesc(
                        userId, NotificationChannel.IN_APP, NotificationStatus.SENT, pageable)
                : notificationRepository.findByUserIdAndChannelAndStatusOrderByCreatedAtDesc(
                        userId, NotificationChannel.IN_APP, NotificationStatus.SENT, pageable);
        return toPageResponse(result);
    }

    public UnreadCountResponse getUnreadCount(UUID userId) {
        long count = notificationRepository.countByUserIdAndChannelAndStatusAndReadAtIsNull(
                userId, NotificationChannel.IN_APP, NotificationStatus.SENT);
        return new UnreadCountResponse(count);
    }

    public NotificationResponse markAsRead(UUID notificationId, AuthenticatedUser actor) {
        NotificationEntity entity = writeTx.execute(status -> {
            NotificationEntity found = notificationRepository.findById(notificationId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Notification not found"));
            if (!actor.isPrivilegedServiceOrStaff() && !found.getUserId().equals(actor.userId())) {
                throw new ApiException(HttpStatus.FORBIDDEN, "You do not have access to this notification");
            }
            found.markRead(Instant.now());
            return notificationRepository.save(found);
        });
        return NotificationResponse.from(entity);
    }

    public MarkAllReadResponse markAllAsRead(UUID userId) {
        Integer updated = writeTx.execute(status -> notificationRepository.markAllAsRead(
                userId, NotificationChannel.IN_APP, NotificationStatus.SENT, Instant.now()));
        return new MarkAllReadResponse(updated != null ? updated : 0);
    }

    public NotificationPreferenceResponse getPreferences(UUID userId) {
        NotificationPreferenceEntity pref = preferenceRepository.findById(userId)
                .orElseGet(() -> NotificationPreferenceEntity.defaultsFor(userId, Instant.now()));
        return NotificationPreferenceResponse.from(pref);
    }

    public NotificationPreferenceResponse updatePreferences(UUID userId, UpdatePreferenceRequest request) {
        NotificationPreferenceEntity saved = writeTx.execute(status -> {
            Instant now = Instant.now();
            NotificationPreferenceEntity entity = preferenceRepository.findById(userId)
                    .orElseGet(() -> NotificationPreferenceEntity.defaultsFor(userId, now));
            entity.update(
                    request.inAppEnabled(),
                    request.emailEnabled(),
                    request.orderUpdatesEnabled(),
                    request.paymentUpdatesEnabled(),
                    request.marketingEnabled(),
                    request.overrideEmail(),
                    now
            );
            return preferenceRepository.save(entity);
        });
        return NotificationPreferenceResponse.from(saved);
    }

    public PageResponse<NotificationResponse> listAdminNotifications(
            UUID userId,
            NotificationChannel channel,
            NotificationStatus status,
            int page,
            int size
    ) {
        Pageable pageable = PageRequest.of(
                Math.max(0, page),
                clampPageSize(size),
                Sort.by(Sort.Direction.DESC, "createdAt")
        );
        Specification<NotificationEntity> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (userId != null) {
                predicates.add(cb.equal(root.get("userId"), userId));
            }
            if (channel != null) {
                predicates.add(cb.equal(root.get("channel"), channel));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        return toPageResponse(notificationRepository.findAll(spec, pageable));
    }

    private PrepareOutcome prepareNotifications(DispatchCommand cmd) {
        if (cmd.eventId() != null && processedEventRepository.existsById(cmd.eventId())) {
            return new PrepareOutcome(true, null, null);
        }

        Instant now = Instant.now();
        NotificationPreferenceEntity preference = preferenceRepository.findById(cmd.userId())
                .orElseGet(() -> NotificationPreferenceEntity.defaultsFor(cmd.userId(), now));
        boolean categoryAllowed = preference.allowsCategory(cmd.category());

        NotificationEntity inApp = persistInAppIfAbsent(cmd, preference, categoryAllowed, now);
        NotificationEntity emailPending = prepareEmailIfApplicable(cmd, preference, categoryAllowed, now);
        return new PrepareOutcome(false, inApp, emailPending);
    }

    private NotificationEntity persistInAppIfAbsent(
            DispatchCommand cmd,
            NotificationPreferenceEntity preference,
            boolean categoryAllowed,
            Instant now
    ) {
        if (cmd.eventId() != null) {
            var existing = notificationRepository.findByEventIdAndChannel(cmd.eventId(), NotificationChannel.IN_APP);
            if (existing.isPresent()) {
                return existing.get();
            }
        }
        boolean sendInApp = categoryAllowed && preference.isInAppEnabled();
        NotificationEntity entity = new NotificationEntity(
                UUID.randomUUID(),
                cmd.userId(),
                cmd.orderId(),
                cmd.eventId(),
                cmd.eventType(),
                cmd.category(),
                NotificationChannel.IN_APP,
                cmd.template(),
                cmd.title(),
                cmd.message(),
                null,
                sendInApp ? NotificationStatus.SENT : NotificationStatus.SKIPPED,
                cmd.correlationId(),
                now,
                sendInApp ? now : null
        );
        NotificationEntity saved = notificationRepository.saveAndFlush(entity);
        if (sendInApp) {
            inAppSentCounter.increment();
        }
        return saved;
    }

    private NotificationEntity prepareEmailIfApplicable(
            DispatchCommand cmd,
            NotificationPreferenceEntity preference,
            boolean categoryAllowed,
            Instant now
    ) {
        String emailTarget = hasText(cmd.recipientEmail()) ? cmd.recipientEmail().trim() : preference.getOverrideEmail();
        if (!hasText(emailTarget)) {
            return null;
        }
        if (cmd.eventId() != null) {
            var existing = notificationRepository.findByEventIdAndChannel(cmd.eventId(), NotificationChannel.EMAIL);
            if (existing.isPresent()) {
                NotificationEntity found = existing.get();
                return found.getStatus() == NotificationStatus.SENT || found.getStatus() == NotificationStatus.SKIPPED
                        ? null
                        : found;
            }
        }
        boolean sendEmail = categoryAllowed && preference.isEmailEnabled();
        NotificationEntity entity = new NotificationEntity(
                UUID.randomUUID(),
                cmd.userId(),
                cmd.orderId(),
                cmd.eventId(),
                cmd.eventType(),
                cmd.category(),
                NotificationChannel.EMAIL,
                cmd.template(),
                cmd.title(),
                cmd.message(),
                emailTarget,
                sendEmail ? NotificationStatus.PENDING : NotificationStatus.SKIPPED,
                cmd.correlationId(),
                now,
                null
        );
        NotificationEntity saved = notificationRepository.saveAndFlush(entity);
        return sendEmail ? saved : null;
    }

    private void recordProcessedEventIfPresent(DispatchCommand cmd) {
        if (cmd.eventId() != null) {
            processedEventRepository.insertIfAbsent(
                    cmd.eventId(), cmd.eventType(), CONSUMER_GROUP, Instant.now());
        }
    }

    private PageResponse<NotificationResponse> toPageResponse(Page<NotificationEntity> page) {
        return new PageResponse<>(
                page.getContent().stream().map(NotificationResponse::from).toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }

    private int clampPageSize(int size) {
        return Math.min(Math.max(size, 1), 100);
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private String truncate(String value, int maxLen) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLen ? value : value.substring(0, maxLen);
    }

    private record PrepareOutcome(boolean duplicate, NotificationEntity inApp, NotificationEntity emailPending) {
    }
}
