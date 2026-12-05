package com.commerceadda.payment.service;

import com.commerceadda.contracts.events.EventTypes;
import com.commerceadda.contracts.events.KafkaTopics;
import com.commerceadda.contracts.events.MarketplaceEvents.PaymentFailedPayload;
import com.commerceadda.contracts.events.MarketplaceEvents.PaymentRefundedPayload;
import com.commerceadda.contracts.events.MarketplaceEvents.PaymentSucceededPayload;
import com.commerceadda.payment.config.PaymentProperties;
import com.commerceadda.payment.domain.AttemptType;
import com.commerceadda.payment.domain.OutboxEventEntity;
import com.commerceadda.payment.domain.OutboxStatus;
import com.commerceadda.payment.domain.PaymentAttemptEntity;
import com.commerceadda.payment.domain.PaymentEntity;
import com.commerceadda.payment.domain.PaymentStatus;
import com.commerceadda.payment.domain.WebhookEventEntity;
import com.commerceadda.payment.domain.WebhookStatus;
import com.commerceadda.payment.exception.ApiException;
import com.commerceadda.payment.repository.OutboxEventRepository;
import com.commerceadda.payment.repository.PaymentAttemptRepository;
import com.commerceadda.payment.repository.PaymentRepository;
import com.commerceadda.payment.repository.WebhookEventRepository;
import com.commerceadda.payment.security.AuthenticatedUser;
import com.commerceadda.payment.security.HmacSignatureVerifier;
import com.commerceadda.payment.service.SimulatedPaymentProvider.ProviderChargeResult;
import com.commerceadda.payment.web.CorrelationIdFilter;
import com.commerceadda.payment.web.dto.PaymentDtos.PaymentAttemptResponse;
import com.commerceadda.payment.web.dto.PaymentDtos.PaymentIntentRequest;
import com.commerceadda.payment.web.dto.PaymentDtos.PaymentResponse;
import com.commerceadda.payment.web.dto.PaymentDtos.WebhookAckResponse;
import com.commerceadda.payment.web.dto.PaymentDtos.WebhookPayload;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final PaymentAttemptRepository attemptRepository;
    private final WebhookEventRepository webhookRepository;
    private final OutboxEventRepository outboxRepository;
    private final SimulatedPaymentProvider provider;
    private final HmacSignatureVerifier signatureVerifier;
    private final PaymentProperties properties;
    private final ObjectMapper objectMapper;
    private final Validator validator;
    private final TransactionTemplate writeTx;
    private final TransactionTemplate readTx;

    public PaymentService(
            PaymentRepository paymentRepository,
            PaymentAttemptRepository attemptRepository,
            WebhookEventRepository webhookRepository,
            OutboxEventRepository outboxRepository,
            SimulatedPaymentProvider provider,
            HmacSignatureVerifier signatureVerifier,
            PaymentProperties properties,
            ObjectMapper objectMapper,
            Validator validator,
            PlatformTransactionManager transactionManager
    ) {
        this.paymentRepository = paymentRepository;
        this.attemptRepository = attemptRepository;
        this.webhookRepository = webhookRepository;
        this.outboxRepository = outboxRepository;
        this.provider = provider;
        this.signatureVerifier = signatureVerifier;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.validator = validator;
        this.writeTx = new TransactionTemplate(transactionManager);
        this.readTx = new TransactionTemplate(transactionManager);
        this.readTx.setReadOnly(true);
    }

    public PaymentResponse createAndProcessIntent(
            AuthenticatedUser actor,
            String idempotencyKey,
            PaymentIntentRequest request
    ) {
        if (!actor.isPrivilegedServiceOrStaff() && !request.userId().equals(actor.userId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Cannot initiate payment for another user");
        }
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Idempotency-Key header is required");
        }
        String normalizedKey = idempotencyKey.trim();
        if (normalizedKey.length() > 128) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Idempotency-Key must not exceed 128 characters");
        }

        String requestHash = hashIntentRequest(request);
        Optional<PaymentResponse> existing = readTx.execute(tx -> checkExistingIdempotency(normalizedKey, requestHash, request.orderId()));
        if (existing != null && existing.isPresent()) {
            return existing.get();
        }

        String correlationId = resolveCorrelationId();
        UUID paymentId = UUID.randomUUID();

        // Phase 1 TX: Persist CREATED -> PROCESSING record cleanly claiming Idempotency-Key
        PaymentEntity claimed;
        try {
            claimed = writeTx.execute(tx -> {
                Optional<PaymentEntity> raced = paymentRepository.findByIdempotencyKey(normalizedKey);
                if (raced.isPresent()) {
                    return raced.get();
                }
                if (paymentRepository.findByOrderId(request.orderId()).isPresent()) {
                    throw new ApiException(HttpStatus.CONFLICT,
                            "Payment already exists for order " + request.orderId() + " under a different Idempotency-Key");
                }
                PaymentEntity p = new PaymentEntity();
                p.setId(paymentId);
                p.setOrderId(request.orderId());
                p.setUserId(request.userId());
                p.setAmount(request.amount().setScale(2, RoundingMode.HALF_UP));
                p.setCurrency(request.currency());
                p.setPaymentMethod(request.paymentMethod().trim().toUpperCase());
                p.setStatus(PaymentStatus.PROCESSING);
                p.setIdempotencyKey(normalizedKey);
                p.setRequestHash(requestHash);
                p.setSimulatedOutcome(request.simulatedOutcome());
                p.setReconciliationAttempts(0);
                p.setCorrelationId(correlationId);
                return paymentRepository.saveAndFlush(p);
            });
        } catch (DataIntegrityViolationException race) {
            PaymentResponse winner = readTx.execute(tx ->
                    checkExistingIdempotency(normalizedKey, requestHash, request.orderId()).orElse(null));
            if (winner != null) {
                return winner;
            }
            throw new ApiException(HttpStatus.CONFLICT, "Duplicate payment conflict for order or idempotency key");
        }

        if (claimed == null) {
            throw new IllegalStateException("Failed to claim payment record");
        }
        if (!claimed.getId().equals(paymentId)) {
            if (!claimed.getRequestHash().equals(requestHash)) {
                throw new ApiException(HttpStatus.CONFLICT,
                        "Idempotency-Key already used with a different payment payload");
            }
            return readTx.execute(tx -> toResponse(claimed));
        }

        // Phase 2: Call provider outside DB lock/transaction
        ProviderChargeResult charge = provider.charge(
                request.orderId(),
                request.amount(),
                request.currency(),
                request.paymentMethod(),
                request.simulatedOutcome()
        );

        // Phase 3 TX: Persist provider outcome, attempt, and outbox event
        return writeTx.execute(tx -> {
            PaymentEntity entity = paymentRepository.findById(paymentId).orElseThrow();
            entity.setProviderReference(charge.providerReference());
            entity.setStatus(charge.status());
            if (charge.status() == PaymentStatus.FAILED) {
                entity.setFailureReason(charge.message());
            } else if (charge.status() == PaymentStatus.UNKNOWN) {
                entity.setFailureReason(charge.message());
                entity.setNextReconciliationAt(Instant.now().plusSeconds(properties.reconciliationDelaySeconds()));
            }
            PaymentEntity saved = paymentRepository.saveAndFlush(entity);

            recordAttempt(saved.getId(), 1, AttemptType.CHARGE, charge.status(),
                    charge.providerReference(), charge.responseCode(), charge.message());

            if (charge.status() == PaymentStatus.SUCCEEDED) {
                appendOutbox(saved.getId(), saved.getOrderId(), EventTypes.PAYMENT_SUCCEEDED, correlationId,
                        new PaymentSucceededPayload(saved.getId(), saved.getOrderId(), saved.getUserId(),
                                charge.providerReference(), saved.getAmount(), saved.getCurrency()));
            } else if (charge.status() == PaymentStatus.FAILED) {
                appendOutbox(saved.getId(), saved.getOrderId(), EventTypes.PAYMENT_FAILED, correlationId,
                        new PaymentFailedPayload(saved.getId(), saved.getOrderId(), saved.getUserId(),
                                charge.message()));
            }
            return toResponse(saved);
        });
    }

    public PaymentResponse getByOrderId(AuthenticatedUser actor, UUID orderId) {
        return readTx.execute(tx -> {
            PaymentEntity entity = paymentRepository.findByOrderId(orderId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Payment not found for order " + orderId));
            if (!actor.isPrivilegedServiceOrStaff() && !entity.getUserId().equals(actor.userId())) {
                throw new ApiException(HttpStatus.FORBIDDEN, "You do not own this payment");
            }
            return toResponse(entity);
        });
    }

    public PaymentResponse refundPayment(UUID paymentId, String reason) {
        PaymentEntity current = readTx.execute(tx -> paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Payment not found: " + paymentId)));
        if (current == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Payment not found: " + paymentId);
        }
        if (current.getStatus() == PaymentStatus.REFUNDED) {
            return readTx.execute(tx -> toResponse(current));
        }
        if (current.getStatus() != PaymentStatus.SUCCEEDED) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Only SUCCEEDED payments can be refunded (current status: " + current.getStatus() + ")");
        }

        String normalizedReason = (reason != null && !reason.isBlank()) ? reason.trim() : "Refund issued";
        String refundRef = provider.issueRefund(current, normalizedReason);
        String correlationId = resolveCorrelationId();

        return writeTx.execute(tx -> {
            PaymentEntity entity = paymentRepository.findById(paymentId).orElseThrow();
            if (entity.getStatus() != PaymentStatus.SUCCEEDED) {
                throw new ApiException(HttpStatus.CONFLICT, "Payment state changed concurrently");
            }
            entity.setStatus(PaymentStatus.REFUNDED);
            entity.setRefundReference(refundRef);
            entity.setRefundedAt(Instant.now());
            PaymentEntity saved = paymentRepository.saveAndFlush(entity);

            int nextAttempt = attemptRepository.countByPaymentId(paymentId) + 1;
            recordAttempt(paymentId, nextAttempt, AttemptType.REFUND, PaymentStatus.REFUNDED,
                    refundRef, "REFUND_CAPTURED", normalizedReason);
            appendOutbox(paymentId, saved.getOrderId(), EventTypes.PAYMENT_REFUNDED, correlationId,
                    new PaymentRefundedPayload(paymentId, saved.getOrderId(), saved.getUserId(),
                            refundRef, normalizedReason));
            return toResponse(saved);
        });
    }

    public WebhookAckResponse processWebhook(String rawPayload, String signatureHeader) {
        if (!signatureVerifier.verify(rawPayload, signatureHeader)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid or missing X-Webhook-Signature");
        }

        WebhookPayload payload = parseAndValidateWebhook(rawPayload);
        Optional<WebhookEventEntity> duplicateOpt = readTx.execute(tx ->
                webhookRepository.findByProviderEventId(payload.providerEventId()));
        if (duplicateOpt != null && duplicateOpt.isPresent()) {
            WebhookEventEntity dup = duplicateOpt.get();
            PaymentEntity payment = dup.getOrderId() != null
                    ? readTx.execute(tx -> paymentRepository.findByOrderId(dup.getOrderId()).orElse(null))
                    : null;
            return new WebhookAckResponse(
                    payload.providerEventId(),
                    payload.eventType(),
                    WebhookStatus.IGNORED_DUPLICATE,
                    payment != null ? payment.getId() : null,
                    payment != null ? payment.getStatus() : null
            );
        }

        String correlationId = resolveCorrelationId();
        try {
            return writeTx.execute(tx -> applyWebhookTransactionally(payload, rawPayload, signatureHeader.trim(), correlationId));
        } catch (DataIntegrityViolationException race) {
            return new WebhookAckResponse(
                    payload.providerEventId(),
                    payload.eventType(),
                    WebhookStatus.IGNORED_DUPLICATE,
                    null,
                    null
            );
        }
    }

    public int reconcileDuePayments(Instant now) {
        List<PaymentEntity> due = readTx.execute(tx -> paymentRepository.findDueForReconciliation(
                PaymentStatus.UNKNOWN,
                now,
                properties.maxReconciliationAttempts(),
                PageRequest.of(0, 50)
        ));
        if (due == null || due.isEmpty()) {
            return 0;
        }
        int processed = 0;
        for (PaymentEntity payment : due) {
            reconcilePayment(payment.getId(), null, null);
            processed++;
        }
        return processed;
    }

    public PaymentResponse reconcilePayment(UUID paymentId, PaymentStatus forcedOutcome, String reason) {
        PaymentEntity current = readTx.execute(tx -> paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Payment not found: " + paymentId)));
        if (current == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Payment not found: " + paymentId);
        }
        if (current.getStatus() != PaymentStatus.UNKNOWN) {
            return readTx.execute(tx -> toResponse(current));
        }

        ProviderChargeResult probe;
        if (forcedOutcome != null) {
            if (forcedOutcome != PaymentStatus.SUCCEEDED && forcedOutcome != PaymentStatus.FAILED) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        "Reconciliation outcome must be SUCCEEDED or FAILED");
            }
            probe = new ProviderChargeResult(
                    forcedOutcome,
                    current.getProviderReference(),
                    "MANUAL_RECONCILE",
                    reason != null && !reason.isBlank() ? reason.trim() : "Manual reconciliation resolved payment"
            );
        } else {
            probe = provider.queryStatus(current);
        }

        String correlationId = resolveCorrelationId();
        return writeTx.execute(tx -> {
            PaymentEntity entity = paymentRepository.findById(paymentId).orElseThrow();
            if (entity.getStatus() != PaymentStatus.UNKNOWN) {
                return toResponse(entity);
            }
            int attemptsCount = entity.getReconciliationAttempts() + 1;
            entity.setReconciliationAttempts(attemptsCount);

            if (probe.status() == PaymentStatus.SUCCEEDED) {
                entity.setStatus(PaymentStatus.SUCCEEDED);
                entity.setFailureReason(null);
                entity.setNextReconciliationAt(null);
                appendOutbox(entity.getId(), entity.getOrderId(), EventTypes.PAYMENT_SUCCEEDED, correlationId,
                        new PaymentSucceededPayload(entity.getId(), entity.getOrderId(), entity.getUserId(),
                                entity.getProviderReference(), entity.getAmount(), entity.getCurrency()));
            } else if (probe.status() == PaymentStatus.FAILED) {
                entity.setStatus(PaymentStatus.FAILED);
                entity.setFailureReason(probe.message());
                entity.setNextReconciliationAt(null);
                appendOutbox(entity.getId(), entity.getOrderId(), EventTypes.PAYMENT_FAILED, correlationId,
                        new PaymentFailedPayload(entity.getId(), entity.getOrderId(), entity.getUserId(),
                                probe.message()));
            } else {
                long delaySec = Math.max(1L, properties.reconciliationDelaySeconds());
                long multiplier = 1L << Math.min(attemptsCount, 4);
                entity.setNextReconciliationAt(Instant.now().plusSeconds(delaySec * multiplier));
            }

            PaymentEntity saved = paymentRepository.saveAndFlush(entity);
            int nextSeq = attemptRepository.countByPaymentId(paymentId) + 1;
            recordAttempt(paymentId, nextSeq, AttemptType.RECONCILE, probe.status(),
                    probe.providerReference(), probe.responseCode(), probe.message());
            return toResponse(saved);
        });
    }

    public Page<PaymentResponse> listAdminPayments(PaymentStatus status, Pageable pageable) {
        return readTx.execute(tx -> {
            Page<PaymentEntity> page = (status != null)
                    ? paymentRepository.findByStatusOrderByCreatedAtDesc(status, pageable)
                    : paymentRepository.findAllByOrderByCreatedAtDesc(pageable);
            return page.map(this::toResponse);
        });
    }

    public PaymentResponse getAdminPayment(UUID paymentId) {
        return readTx.execute(tx -> {
            PaymentEntity entity = paymentRepository.findById(paymentId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Payment not found: " + paymentId));
            return toResponse(entity);
        });
    }

    private WebhookAckResponse applyWebhookTransactionally(
            WebhookPayload payload,
            String rawPayload,
            String signature,
            String correlationId
    ) {
        Optional<WebhookEventEntity> duplicate = webhookRepository.findByProviderEventId(payload.providerEventId());
        if (duplicate.isPresent()) {
            return new WebhookAckResponse(
                    payload.providerEventId(), payload.eventType(), WebhookStatus.IGNORED_DUPLICATE, null, null);
        }

        PaymentEntity payment = resolveWebhookPayment(payload);
        PaymentStatus target = switch (payload.eventType().trim().toLowerCase()) {
            case "payment.succeeded" -> PaymentStatus.SUCCEEDED;
            case "payment.failed" -> PaymentStatus.FAILED;
            case "payment.refunded" -> PaymentStatus.REFUNDED;
            default -> throw new ApiException(HttpStatus.BAD_REQUEST, "Unsupported webhook eventType: " + payload.eventType());
        };

        if (payment.getStatus() == target) {
            saveWebhookEvent(payload, payment, signature, rawPayload, WebhookStatus.IGNORED_DUPLICATE);
            return new WebhookAckResponse(
                    payload.providerEventId(), payload.eventType(), WebhookStatus.IGNORED_DUPLICATE,
                    payment.getId(), payment.getStatus());
        }

        validateWebhookTransition(payment.getStatus(), target);

        payment.setStatus(target);
        if (target == PaymentStatus.SUCCEEDED) {
            payment.setFailureReason(null);
            payment.setNextReconciliationAt(null);
            appendOutbox(payment.getId(), payment.getOrderId(), EventTypes.PAYMENT_SUCCEEDED, correlationId,
                    new PaymentSucceededPayload(payment.getId(), payment.getOrderId(), payment.getUserId(),
                            payment.getProviderReference(), payment.getAmount(), payment.getCurrency()));
        } else if (target == PaymentStatus.FAILED) {
            String reason = payload.failureReason() != null ? payload.failureReason() : "Provider webhook reported failure";
            payment.setFailureReason(reason);
            payment.setNextReconciliationAt(null);
            appendOutbox(payment.getId(), payment.getOrderId(), EventTypes.PAYMENT_FAILED, correlationId,
                    new PaymentFailedPayload(payment.getId(), payment.getOrderId(), payment.getUserId(), reason));
        } else if (target == PaymentStatus.REFUNDED) {
            payment.setRefundedAt(Instant.now());
            appendOutbox(payment.getId(), payment.getOrderId(), EventTypes.PAYMENT_REFUNDED, correlationId,
                    new PaymentRefundedPayload(payment.getId(), payment.getOrderId(), payment.getUserId(),
                            payment.getRefundReference(), "Webhook refund confirmation"));
        }

        PaymentEntity saved = paymentRepository.saveAndFlush(payment);
        int seq = attemptRepository.countByPaymentId(saved.getId()) + 1;
        recordAttempt(saved.getId(), seq, AttemptType.WEBHOOK_UPDATE, target,
                saved.getProviderReference(), payload.eventType(), "Applied webhook event " + payload.providerEventId());
        saveWebhookEvent(payload, saved, signature, rawPayload, WebhookStatus.PROCESSED);

        return new WebhookAckResponse(
                payload.providerEventId(), payload.eventType(), WebhookStatus.PROCESSED, saved.getId(), saved.getStatus());
    }

    private PaymentEntity resolveWebhookPayment(WebhookPayload payload) {
        if (payload.orderId() != null) {
            return paymentRepository.findByOrderId(payload.orderId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Payment not found for order " + payload.orderId()));
        }
        if (payload.providerReference() != null && !payload.providerReference().isBlank()) {
            return paymentRepository.findByProviderReference(payload.providerReference().trim())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Payment not found for providerReference"));
        }
        throw new ApiException(HttpStatus.BAD_REQUEST, "Webhook must contain orderId or providerReference");
    }

    private void validateWebhookTransition(PaymentStatus current, PaymentStatus target) {
        boolean allowed = switch (target) {
            case SUCCEEDED, FAILED -> current == PaymentStatus.PROCESSING || current == PaymentStatus.UNKNOWN || current == PaymentStatus.CREATED;
            case REFUNDED -> current == PaymentStatus.SUCCEEDED;
            default -> false;
        };
        if (!allowed) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Conflicting webhook transition from %s to %s".formatted(current, target));
        }
    }

    private void saveWebhookEvent(
            WebhookPayload payload,
            PaymentEntity payment,
            String signature,
            String rawPayload,
            WebhookStatus status
    ) {
        WebhookEventEntity event = new WebhookEventEntity();
        event.setId(UUID.randomUUID());
        event.setProviderEventId(payload.providerEventId());
        event.setEventType(payload.eventType());
        event.setOrderId(payment.getOrderId());
        event.setProviderReference(payment.getProviderReference());
        event.setSignature(signature);
        event.setPayload(rawPayload);
        event.setStatus(status);
        webhookRepository.saveAndFlush(event);
    }

    private Optional<PaymentResponse> checkExistingIdempotency(String key, String requestHash, UUID orderId) {
        Optional<PaymentEntity> byKey = paymentRepository.findByIdempotencyKey(key);
        if (byKey.isPresent()) {
            PaymentEntity entity = byKey.get();
            if (!entity.getRequestHash().equals(requestHash)) {
                throw new ApiException(HttpStatus.CONFLICT, "Idempotency-Key already used with a different payment payload");
            }
            return Optional.of(toResponse(entity));
        }
        Optional<PaymentEntity> byOrder = paymentRepository.findByOrderId(orderId);
        if (byOrder.isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Payment already exists for order " + orderId + " under a different Idempotency-Key");
        }
        return Optional.empty();
    }

    private WebhookPayload parseAndValidateWebhook(String rawPayload) {
        try {
            WebhookPayload parsed = objectMapper.readValue(rawPayload, WebhookPayload.class);
            Set<ConstraintViolation<WebhookPayload>> violations = validator.validate(parsed);
            if (!violations.isEmpty()) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        "Invalid webhook payload: " + violations.iterator().next().getMessage());
            }
            return parsed;
        } catch (JsonProcessingException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Malformed webhook JSON payload");
        }
    }

    private void recordAttempt(
            UUID paymentId,
            int attemptNumber,
            AttemptType type,
            PaymentStatus outcome,
            String providerReference,
            String responseCode,
            String message
    ) {
        PaymentAttemptEntity attempt = new PaymentAttemptEntity();
        attempt.setId(UUID.randomUUID());
        attempt.setPaymentId(paymentId);
        attempt.setAttemptNumber(attemptNumber);
        attempt.setAttemptType(type);
        attempt.setOutcome(outcome);
        attempt.setProviderReference(providerReference);
        attempt.setResponseCode(responseCode);
        attempt.setMessage(message);
        attemptRepository.save(attempt);
    }

    private void appendOutbox(
            UUID aggregateId,
            UUID orderId,
            String eventType,
            String correlationId,
            Object payload
    ) {
        OutboxEventEntity outbox = new OutboxEventEntity();
        outbox.setId(UUID.randomUUID());
        outbox.setAggregateType("PAYMENT");
        outbox.setAggregateId(aggregateId);
        outbox.setEventType(eventType);
        outbox.setTopic(KafkaTopics.topicForEventType(eventType));
        outbox.setPartitionKey(orderId.toString());
        outbox.setCorrelationId(correlationId);
        outbox.setStatus(OutboxStatus.PENDING);
        try {
            outbox.setPayload(objectMapper.writeValueAsString(payload));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize payment outbox payload", ex);
        }
        outboxRepository.save(outbox);
    }

    private PaymentResponse toResponse(PaymentEntity entity) {
        List<PaymentAttemptResponse> attempts = attemptRepository.findAllByPaymentIdOrderByCreatedAtAsc(entity.getId())
                .stream()
                .map(a -> new PaymentAttemptResponse(
                        a.getId(),
                        a.getAttemptNumber(),
                        a.getAttemptType(),
                        a.getOutcome(),
                        a.getProviderReference(),
                        a.getResponseCode(),
                        a.getMessage(),
                        a.getCreatedAt()
                ))
                .toList();
        return new PaymentResponse(
                entity.getId(),
                entity.getOrderId(),
                entity.getUserId(),
                entity.getAmount(),
                entity.getCurrency(),
                entity.getPaymentMethod(),
                entity.getStatus(),
                entity.getProviderReference(),
                entity.getFailureReason(),
                entity.getIdempotencyKey(),
                entity.getReconciliationAttempts(),
                entity.getNextReconciliationAt(),
                entity.getRefundReference(),
                entity.getRefundedAt(),
                entity.getCorrelationId(),
                attempts,
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }

    private String hashIntentRequest(PaymentIntentRequest request) {
        try {
            String canonical = request.orderId() + "|" + request.userId() + "|"
                    + request.amount().setScale(2, RoundingMode.HALF_UP) + "|"
                    + request.currency() + "|" + request.paymentMethod().trim().toUpperCase();
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private String resolveCorrelationId() {
        String mdc = MDC.get(CorrelationIdFilter.MDC_KEY);
        return (mdc != null && !mdc.isBlank()) ? mdc : UUID.randomUUID().toString();
    }
}
