package com.commerceadda.payment.service;

import com.commerceadda.payment.config.PaymentProperties;
import com.commerceadda.payment.domain.PaymentEntity;
import com.commerceadda.payment.domain.PaymentStatus;
import com.commerceadda.payment.exception.ApiException;
import com.commerceadda.payment.repository.OutboxEventRepository;
import com.commerceadda.payment.repository.PaymentAttemptRepository;
import com.commerceadda.payment.repository.PaymentRepository;
import com.commerceadda.payment.repository.WebhookEventRepository;
import com.commerceadda.payment.security.AuthenticatedUser;
import com.commerceadda.payment.security.HmacSignatureVerifier;
import com.commerceadda.payment.web.dto.PaymentDtos.PaymentIntentRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validation;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentServiceUnitTest {

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private PaymentAttemptRepository attemptRepository;

    @Mock
    private WebhookEventRepository webhookRepository;

    @Mock
    private OutboxEventRepository outboxRepository;

    @Mock
    private PlatformTransactionManager transactionManager;

    private PaymentService paymentService;

    @BeforeEach
    void setUp() {
        lenient().when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        PaymentProperties props = new PaymentProperties(
                "commerceadda_dev_webhook_secret_key_32bytes", 30, 30000, 10);
        paymentService = new PaymentService(
                paymentRepository,
                attemptRepository,
                webhookRepository,
                outboxRepository,
                new SimulatedPaymentProvider(),
                new HmacSignatureVerifier(props),
                props,
                new ObjectMapper(),
                Validation.buildDefaultValidatorFactory().getValidator(),
                transactionManager
        );
    }

    @Test
    void enforcesCustomerOwnershipAndRequiredIdempotencyKey() {
        UUID userA = UUID.randomUUID();
        UUID userB = UUID.randomUUID();
        AuthenticatedUser customerA = new AuthenticatedUser(userA, "a@commerceadda.dev", Set.of("CUSTOMER"), null);

        assertThatThrownBy(() -> paymentService.createAndProcessIntent(
                customerA,
                "key-1",
                new PaymentIntentRequest(UUID.randomUUID(), userB, new BigDecimal("100.00"), "INR", "CARD", null)
        ))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

        assertThatThrownBy(() -> paymentService.createAndProcessIntent(
                customerA,
                " ",
                new PaymentIntentRequest(UUID.randomUUID(), userA, new BigDecimal("100.00"), "INR", "CARD", null)
        ))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void rejectsInvalidRefundStatesAndInvalidWebhookSignature() {
        UUID paymentId = UUID.randomUUID();
        PaymentEntity failed = new PaymentEntity();
        failed.setId(paymentId);
        failed.setStatus(PaymentStatus.FAILED);
        when(paymentRepository.findById(paymentId)).thenReturn(Optional.of(failed));

        assertThatThrownBy(() -> paymentService.refundPayment(paymentId, "Duplicate order"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));

        assertThatThrownBy(() -> paymentService.processWebhook("{\"providerEventId\":\"e1\"}", "bad-sig"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));
    }
}
