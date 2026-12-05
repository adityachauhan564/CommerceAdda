package com.commerceadda.order.service;

import com.commerceadda.contracts.events.EventTypes;
import com.commerceadda.contracts.events.MarketplaceEvents.OrderCreatedPayload;
import com.commerceadda.contracts.events.MarketplaceEvents.OrderLineItemPayload;
import com.commerceadda.order.client.CartClient;
import com.commerceadda.order.client.CartClient.CartItemSnapshot;
import com.commerceadda.order.client.CartClient.CartSnapshot;
import com.commerceadda.order.client.CatalogClient;
import com.commerceadda.order.client.CatalogClient.ProductSnapshot;
import com.commerceadda.order.client.IdentityClient;
import com.commerceadda.order.client.IdentityClient.AddressSnapshot;
import com.commerceadda.order.client.InventoryClient;
import com.commerceadda.order.client.InventoryClient.ReservationLine;
import com.commerceadda.order.client.InventoryClient.StepAck;
import com.commerceadda.order.config.OrderProperties;
import com.commerceadda.order.domain.IdempotencyKeyEntity;
import com.commerceadda.order.domain.OrderEntity;
import com.commerceadda.order.domain.OrderItemEntity;
import com.commerceadda.order.domain.OrderStatus;
import com.commerceadda.order.domain.OrderStatusHistoryEntity;
import com.commerceadda.order.domain.SagaInstanceEntity;
import com.commerceadda.order.domain.SagaStatus;
import com.commerceadda.order.domain.SagaStep;
import com.commerceadda.order.domain.SellerSubOrderEntity;
import com.commerceadda.order.domain.SubOrderStatus;
import com.commerceadda.order.exception.ApiException;
import com.commerceadda.order.repository.IdempotencyKeyRepository;
import com.commerceadda.order.repository.OrderItemRepository;
import com.commerceadda.order.repository.OrderRepository;
import com.commerceadda.order.repository.OrderStatusHistoryRepository;
import com.commerceadda.order.repository.SagaInstanceRepository;
import com.commerceadda.order.repository.SellerSubOrderRepository;
import com.commerceadda.order.service.OrderPricingService.PricedLine;
import com.commerceadda.order.service.OrderPricingService.PricedOrderBreakdown;
import com.commerceadda.order.service.OrderPricingService.PricedSellerGroup;
import com.commerceadda.order.web.CorrelationIdFilter;
import com.commerceadda.order.web.dto.OrderDtos.CheckoutItemInput;
import com.commerceadda.order.web.dto.OrderDtos.CheckoutRequest;
import com.commerceadda.order.web.dto.OrderDtos.OrderItemResponse;
import com.commerceadda.order.web.dto.OrderDtos.OrderResponse;
import com.commerceadda.order.web.dto.OrderDtos.SellerSubOrderResponse;
import com.commerceadda.order.web.dto.OrderDtos.ShippingAddressInput;
import com.commerceadda.order.web.dto.OrderDtos.UpdateSubOrderStatusRequest;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class OrderService {

    private static final int MAX_ITEM_QUANTITY = 99;

    private final OrderRepository orderRepository;
    private final SellerSubOrderRepository subOrderRepository;
    private final OrderItemRepository itemRepository;
    private final OrderStatusHistoryRepository historyRepository;
    private final SagaInstanceRepository sagaRepository;
    private final IdempotencyKeyRepository idempotencyRepository;
    private final CatalogClient catalogClient;
    private final CartClient cartClient;
    private final IdentityClient identityClient;
    private final InventoryClient inventoryClient;
    private final OrderPricingService pricingService;
    private final OrderSagaOrchestrator sagaOrchestrator;
    private final OrderViewMapper viewMapper;
    private final OrderProperties properties;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate writeTx;
    private final TransactionTemplate readTx;

    public OrderService(
            OrderRepository orderRepository,
            SellerSubOrderRepository subOrderRepository,
            OrderItemRepository itemRepository,
            OrderStatusHistoryRepository historyRepository,
            SagaInstanceRepository sagaRepository,
            IdempotencyKeyRepository idempotencyRepository,
            CatalogClient catalogClient,
            CartClient cartClient,
            IdentityClient identityClient,
            InventoryClient inventoryClient,
            OrderPricingService pricingService,
            OrderSagaOrchestrator sagaOrchestrator,
            OrderViewMapper viewMapper,
            OrderProperties properties,
            ObjectMapper objectMapper,
            PlatformTransactionManager transactionManager
    ) {
        this.orderRepository = orderRepository;
        this.subOrderRepository = subOrderRepository;
        this.itemRepository = itemRepository;
        this.historyRepository = historyRepository;
        this.sagaRepository = sagaRepository;
        this.idempotencyRepository = idempotencyRepository;
        this.catalogClient = catalogClient;
        this.cartClient = cartClient;
        this.identityClient = identityClient;
        this.inventoryClient = inventoryClient;
        this.pricingService = pricingService;
        this.sagaOrchestrator = sagaOrchestrator;
        this.viewMapper = viewMapper;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.writeTx = new TransactionTemplate(transactionManager);
        this.readTx = new TransactionTemplate(transactionManager);
        this.readTx.setReadOnly(true);
    }

    public OrderResponse checkout(
            UUID userId,
            String authorizationHeader,
            String idempotencyKey,
            CheckoutRequest request
    ) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Idempotency-Key header is required");
        }
        String normalizedKey = idempotencyKey.trim();
        if (normalizedKey.length() > 128) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Idempotency-Key must not exceed 128 characters");
        }

        String requestHash = hashCheckoutRequest(userId, request);
        Optional<OrderResponse> cached = checkExistingIdempotency(userId, normalizedKey, requestHash);
        if (cached.isPresent()) {
            return cached.get();
        }

        ResolvedAddress address = resolveShippingAddress(request, authorizationHeader);
        boolean checkoutFromCart = request.items() == null || request.items().isEmpty();
        Map<UUID, Integer> requestedQuantities = resolveCheckoutQuantities(request, authorizationHeader, checkoutFromCart);

        Map<UUID, ProductSnapshot> productsById = catalogClient.getActiveProductsBatch(requestedQuantities.keySet());
        PricedOrderBreakdown pricing = pricingService.priceOrder(requestedQuantities, productsById);

        String correlationId = resolveCorrelationId();
        UUID orderId = UUID.randomUUID();
        OrderEntity createdOrder = persistPendingOrder(
                orderId, userId, normalizedKey, requestHash, address,
                pricing, request.paymentMethod(), correlationId
        );

        // If a concurrent duplicate request won the idempotency insert race, return that order cleanly.
        if (!createdOrder.getId().equals(orderId)) {
            return readTx.execute(status -> viewMapper.loadOrderResponse(createdOrder.getId()));
        }

        List<ReservationLine> reservationLines = requestedQuantities.entrySet().stream()
                .map(e -> new ReservationLine(e.getKey(), e.getValue()))
                .toList();

        sagaOrchestrator.executeInitialSaga(
                orderId,
                userId,
                pricing.totalAmount(),
                pricing.currency(),
                request.paymentMethod(),
                request.simulatedPaymentOutcome(),
                correlationId,
                reservationLines
        );

        OrderResponse finalResponse = readTx.execute(status -> viewMapper.loadOrderResponse(orderId));
        if (finalResponse == null) {
            throw new IllegalStateException("Order disappeared after checkout");
        }

        updateIdempotencyResponse(userId, normalizedKey, finalResponse);

        if (checkoutFromCart && finalResponse.status() == OrderStatus.CONFIRMED) {
            cartClient.clearCustomerCartBestEffort(authorizationHeader);
        }

        return finalResponse;
    }

    public Page<OrderResponse> listCustomerOrders(UUID userId, OrderStatus status, Pageable pageable) {
        return readTx.execute(tx -> {
            Page<OrderEntity> page = (status != null)
                    ? orderRepository.findByUserIdAndStatusOrderByCreatedAtDesc(userId, status, pageable)
                    : orderRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);
            return page.map(o -> viewMapper.loadOrderResponse(o.getId()));
        });
    }

    public OrderResponse getCustomerOrder(UUID userId, UUID orderId) {
        return readTx.execute(tx -> {
            OrderEntity order = orderRepository.findById(orderId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found: " + orderId));
            if (!order.getUserId().equals(userId)) {
                throw new ApiException(HttpStatus.FORBIDDEN, "You do not own this order");
            }
            return viewMapper.loadOrderResponse(orderId);
        });
    }

    public OrderResponse cancelCustomerOrder(UUID userId, UUID orderId, String reason) {
        OrderStatus currentStatus = readTx.execute(tx -> {
            OrderEntity order = orderRepository.findById(orderId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found: " + orderId));
            if (!order.getUserId().equals(userId)) {
                throw new ApiException(HttpStatus.FORBIDDEN, "You do not own this order");
            }
            if (order.getStatus() == OrderStatus.CANCELLED) {
                return OrderStatus.CANCELLED;
            }
            if (order.getStatus() == OrderStatus.PAYMENT_UNKNOWN) {
                throw new ApiException(HttpStatus.CONFLICT,
                        "Cannot cancel order while payment outcome is pending reconciliation");
            }
            if (order.getStatus() == OrderStatus.CONFIRMED) {
                throw new ApiException(HttpStatus.CONFLICT,
                        "Confirmed orders cannot be cancelled via checkout compensation directly");
            }
            return order.getStatus();
        });

        if (currentStatus == OrderStatus.CANCELLED) {
            return readTx.execute(tx -> viewMapper.loadOrderResponse(orderId));
        }

        String cancelReason = (reason != null && !reason.isBlank()) ? reason.trim() : "Cancelled by customer";
        String correlationId = resolveCorrelationId();

        writeTx.executeWithoutResult(tx -> {
            OrderEntity order = orderRepository.findById(orderId).orElseThrow();
            OrderStatus prev = order.getStatus();
            order.setStatus(OrderStatus.COMPENSATING);
            order.setCancellationReason(cancelReason);
            orderRepository.save(order);

            OrderStatusHistoryEntity h = new OrderStatusHistoryEntity();
            h.setId(UUID.randomUUID());
            h.setOrderId(orderId);
            h.setFromStatus(prev);
            h.setToStatus(OrderStatus.COMPENSATING);
            h.setReason(cancelReason);
            h.setActorId(userId);
            historyRepository.save(h);
        });

        StepAck ack = inventoryClient.releaseReservations(orderId, cancelReason);
        writeTx.executeWithoutResult(tx -> {
            OrderEntity order = orderRepository.findById(orderId).orElseThrow();
            SagaInstanceEntity saga = sagaRepository.findByOrderId(orderId).orElseThrow();
            if (ack == StepAck.DONE || ack == StepAck.CONFLICT) {
                order.setStatus(OrderStatus.CANCELLED);
                orderRepository.save(order);
                List<SellerSubOrderEntity> subs = subOrderRepository.findAllByOrderIdOrderByCreatedAtAsc(orderId);
                subs.forEach(s -> s.setStatus(SubOrderStatus.CANCELLED));
                subOrderRepository.saveAll(subs);

                OrderStatusHistoryEntity h = new OrderStatusHistoryEntity();
                h.setId(UUID.randomUUID());
                h.setOrderId(orderId);
                h.setFromStatus(OrderStatus.COMPENSATING);
                h.setToStatus(OrderStatus.CANCELLED);
                h.setReason(cancelReason);
                h.setActorId(userId);
                historyRepository.save(h);

                saga.setCurrentStep(SagaStep.FAILED_CANCELLED);
                saga.setStatus(SagaStatus.COMPENSATED);
                saga.setFailureReason(cancelReason);
                saga.setNextRetryAt(null);
                sagaRepository.save(saga);

                viewMapper.appendOutboxEvent(orderId, "order.cancelled", correlationId,
                        Map.of("orderId", orderId, "reason", cancelReason));
            } else {
                saga.setCurrentStep(SagaStep.COMPENSATION_RELEASE);
                saga.setStatus(SagaStatus.WAITING_RECOVERY);
                saga.setFailureReason("Customer cancellation waiting inventory release retry");
                saga.setNextRetryAt(Instant.now().plusSeconds(properties.sagaRecoveryDelaySeconds()));
                sagaRepository.save(saga);
            }
        });

        return readTx.execute(tx -> viewMapper.loadOrderResponse(orderId));
    }

    public Page<SellerSubOrderResponse> listSellerSubOrders(UUID sellerId, SubOrderStatus status, Pageable pageable) {
        requireApprovedSeller(sellerId);
        return readTx.execute(tx -> {
            Page<SellerSubOrderEntity> page = (status != null)
                    ? subOrderRepository.findBySellerIdAndStatusOrderByCreatedAtDesc(sellerId, status, pageable)
                    : subOrderRepository.findBySellerIdOrderByCreatedAtDesc(sellerId, pageable);
            return mapSubOrderPage(page);
        });
    }

    public SellerSubOrderResponse getSellerSubOrder(UUID sellerId, UUID subOrderId) {
        requireApprovedSeller(sellerId);
        return readTx.execute(tx -> {
            SellerSubOrderEntity sub = subOrderRepository.findByIdAndSellerId(subOrderId, sellerId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Seller sub-order not found"));
            List<OrderItemResponse> items = itemRepository.findAllBySellerSubOrderIdOrderByCreatedAtAsc(subOrderId).stream()
                    .map(viewMapper::toItemResponse)
                    .toList();
            return viewMapper.toSubOrderResponse(sub, items);
        });
    }

    public SellerSubOrderResponse updateSellerSubOrderStatus(
            UUID sellerId,
            UUID subOrderId,
            UpdateSubOrderStatusRequest request
    ) {
        requireApprovedSeller(sellerId);
        return writeTx.execute(tx -> {
            SellerSubOrderEntity sub = subOrderRepository.findById(subOrderId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Seller sub-order not found"));
            if (!sub.getSellerId().equals(sellerId)) {
                throw new ApiException(HttpStatus.FORBIDDEN, "You do not own this sub-order");
            }
            if (!isValidSellerTransition(sub.getStatus(), request.status())) {
                throw new ApiException(HttpStatus.CONFLICT,
                        "Invalid seller sub-order transition from %s to %s".formatted(sub.getStatus(), request.status()));
            }
            sub.setStatus(request.status());
            if (request.trackingNumber() != null && !request.trackingNumber().isBlank()) {
                sub.setTrackingNumber(request.trackingNumber().trim());
            }
            if (request.carrier() != null && !request.carrier().isBlank()) {
                sub.setCarrier(request.carrier().trim());
            }
            SellerSubOrderEntity saved = subOrderRepository.save(sub);
            List<OrderItemResponse> items = itemRepository.findAllBySellerSubOrderIdOrderByCreatedAtAsc(subOrderId).stream()
                    .map(viewMapper::toItemResponse)
                    .toList();
            return viewMapper.toSubOrderResponse(saved, items);
        });
    }

    public Page<OrderResponse> listAdminOrders(OrderStatus status, Pageable pageable) {
        return readTx.execute(tx -> {
            Page<OrderEntity> page = (status != null)
                    ? orderRepository.findByStatusOrderByCreatedAtDesc(status, pageable)
                    : orderRepository.findAllByOrderByCreatedAtDesc(pageable);
            return page.map(o -> viewMapper.loadOrderResponse(o.getId()));
        });
    }

    public OrderResponse getAdminOrder(UUID orderId) {
        return readTx.execute(tx -> viewMapper.loadOrderResponse(orderId));
    }

    public OrderResponse reconcileOrder(UUID orderId, UUID adminActorId) {
        sagaOrchestrator.recoverSingleSaga(orderId, adminActorId);
        return readTx.execute(tx -> viewMapper.loadOrderResponse(orderId));
    }

    private Optional<OrderResponse> checkExistingIdempotency(UUID userId, String key, String requestHash) {
        Optional<IdempotencyKeyEntity> existingOpt = readTx.execute(tx ->
                idempotencyRepository.findByUserIdAndIdempotencyKey(userId, key));
        if (existingOpt == null || existingOpt.isEmpty()) {
            return Optional.empty();
        }
        IdempotencyKeyEntity existing = existingOpt.get();
        if (!existing.getRequestHash().equals(requestHash)) {
            throw new ApiException(HttpStatus.CONFLICT, "Idempotency-Key was already used with a different request payload");
        }
        try {
            return Optional.of(objectMapper.readValue(existing.getResponseBody(), OrderResponse.class));
        } catch (JsonProcessingException ex) {
            return Optional.ofNullable(readTx.execute(tx -> viewMapper.loadOrderResponse(existing.getOrderId())));
        }
    }

    private OrderEntity persistPendingOrder(
            UUID orderId,
            UUID userId,
            String idempotencyKey,
            String requestHash,
            ResolvedAddress address,
            PricedOrderBreakdown pricing,
            String paymentMethod,
            String correlationId
    ) {
        try {
            return writeTx.execute(tx -> {
                Optional<IdempotencyKeyEntity> alreadyClaimed =
                        idempotencyRepository.findByUserIdAndIdempotencyKey(userId, idempotencyKey);
                if (alreadyClaimed.isPresent()) {
                    if (!alreadyClaimed.get().getRequestHash().equals(requestHash)) {
                        throw new ApiException(HttpStatus.CONFLICT,
                                "Idempotency-Key was already used with a different request payload");
                    }
                    return orderRepository.findById(alreadyClaimed.get().getOrderId()).orElseThrow();
                }

                String orderNumber = "CA-" + orderId.toString().substring(0, 8).toUpperCase();
                OrderEntity order = new OrderEntity();
                order.setId(orderId);
                order.setOrderNumber(orderNumber);
                order.setUserId(userId);
                order.setStatus(OrderStatus.PENDING);
                order.setCurrency(pricing.currency());
                order.setSubtotalAmount(pricing.subtotalAmount());
                order.setTaxAmount(pricing.taxAmount());
                order.setShippingAmount(pricing.shippingAmount());
                order.setTotalAmount(pricing.totalAmount());
                order.setShippingLabel(address.label());
                order.setShippingRecipientName(address.recipientName());
                order.setShippingPhone(address.phone());
                order.setShippingLine1(address.line1());
                order.setShippingLine2(address.line2());
                order.setShippingCity(address.city());
                order.setShippingState(address.state());
                order.setShippingPostalCode(address.postalCode());
                order.setShippingCountry(address.country());
                order.setPaymentMethod(paymentMethod);
                order.setCorrelationId(correlationId);
                orderRepository.saveAndFlush(order);

                int subIdx = 1;
                List<OrderItemEntity> allItems = new ArrayList<>();
                for (PricedSellerGroup group : pricing.sellerGroups()) {
                    UUID subOrderId = UUID.randomUUID();
                    SellerSubOrderEntity sub = new SellerSubOrderEntity();
                    sub.setId(subOrderId);
                    sub.setOrderId(orderId);
                    sub.setSellerId(group.sellerId());
                    sub.setSubOrderNumber(orderNumber + "-S" + subIdx++);
                    sub.setStatus(SubOrderStatus.PENDING);
                    sub.setCurrency(pricing.currency());
                    sub.setSubtotalAmount(group.subtotalAmount());
                    sub.setTaxAmount(group.taxAmount());
                    sub.setShippingAmount(group.shippingAmount());
                    sub.setTotalAmount(group.totalAmount());
                    subOrderRepository.save(sub);

                    for (PricedLine line : group.lines()) {
                        OrderItemEntity item = new OrderItemEntity();
                        item.setId(UUID.randomUUID());
                        item.setOrderId(orderId);
                        item.setSellerSubOrderId(subOrderId);
                        item.setProductId(line.productId());
                        item.setSellerId(line.sellerId());
                        item.setSku(line.sku());
                        item.setTitle(line.title());
                        item.setSlug(line.slug());
                        item.setImageUrl(line.imageUrl());
                        item.setUnitPrice(line.unitPrice());
                        item.setCurrency(line.currency());
                        item.setQuantity(line.quantity());
                        item.setLineTotal(line.lineTotal());
                        allItems.add(item);
                    }
                }
                itemRepository.saveAll(allItems);

                OrderStatusHistoryEntity history = new OrderStatusHistoryEntity();
                history.setId(UUID.randomUUID());
                history.setOrderId(orderId);
                history.setFromStatus(null);
                history.setToStatus(OrderStatus.PENDING);
                history.setReason("Order checkout submitted");
                history.setActorId(userId);
                historyRepository.save(history);

                SagaInstanceEntity saga = new SagaInstanceEntity();
                saga.setId(UUID.randomUUID());
                saga.setOrderId(orderId);
                saga.setCurrentStep(SagaStep.INVENTORY_RESERVATION);
                saga.setStatus(SagaStatus.IN_PROGRESS);
                saga.setRetryCount(0);
                sagaRepository.save(saga);

                List<OrderLineItemPayload> itemPayloads = allItems.stream()
                        .map(i -> new OrderLineItemPayload(
                                i.getProductId(),
                                i.getSellerId(),
                                i.getSku(),
                                i.getTitle(),
                                i.getQuantity(),
                                i.getUnitPrice()))
                        .toList();
                viewMapper.appendOutboxEvent(orderId, EventTypes.ORDER_CREATED, correlationId,
                        new OrderCreatedPayload(orderId, userId, orderNumber,
                                pricing.totalAmount(), pricing.currency(), itemPayloads));

                IdempotencyKeyEntity idemp = new IdempotencyKeyEntity();
                idemp.setId(UUID.randomUUID());
                idemp.setUserId(userId);
                idemp.setIdempotencyKey(idempotencyKey);
                idemp.setRequestHash(requestHash);
                idemp.setOrderId(orderId);
                idemp.setResponseStatus(201);
                idemp.setResponseBody(writeJson(viewMapper.loadOrderResponse(orderId)));
                idemp.setExpiresAt(Instant.now().plus(properties.idempotencyTtlHours(), ChronoUnit.HOURS));
                idempotencyRepository.saveAndFlush(idemp);

                return order;
            });
        } catch (DataIntegrityViolationException race) {
            IdempotencyKeyEntity winner = readTx.execute(tx ->
                    idempotencyRepository.findByUserIdAndIdempotencyKey(userId, idempotencyKey).orElse(null));
            if (winner != null) {
                if (!winner.getRequestHash().equals(requestHash)) {
                    throw new ApiException(HttpStatus.CONFLICT,
                            "Idempotency-Key was already used with a different request payload");
                }
                return readTx.execute(tx -> orderRepository.findById(winner.getOrderId()).orElseThrow());
            }
            throw race;
        }
    }

    private void updateIdempotencyResponse(UUID userId, String idempotencyKey, OrderResponse finalResponse) {
        writeTx.executeWithoutResult(tx ->
                idempotencyRepository.findByUserIdAndIdempotencyKey(userId, idempotencyKey).ifPresent(entity -> {
                    entity.setResponseBody(writeJson(finalResponse));
                    entity.setResponseStatus(201);
                    idempotencyRepository.save(entity);
                }));
    }

    private ResolvedAddress resolveShippingAddress(CheckoutRequest request, String authorizationHeader) {
        if (request.shippingAddress() != null) {
            ShippingAddressInput addr = request.shippingAddress();
            return new ResolvedAddress(
                    addr.label(), addr.recipientName(), addr.phone(), addr.line1(),
                    addr.line2(), addr.city(), addr.state(), addr.postalCode(), addr.country()
            );
        }
        if (request.shippingAddressId() != null) {
            AddressSnapshot addr = identityClient.getUserAddress(request.shippingAddressId(), authorizationHeader);
            return new ResolvedAddress(
                    addr.label(), addr.recipientName(), addr.phone(), addr.line1(),
                    addr.line2(), addr.city(), addr.state(), addr.postalCode(), addr.country()
            );
        }
        throw new ApiException(HttpStatus.BAD_REQUEST, "Either shippingAddressId or shippingAddress is required");
    }

    private Map<UUID, Integer> resolveCheckoutQuantities(
            CheckoutRequest request,
            String authorizationHeader,
            boolean checkoutFromCart
    ) {
        Map<UUID, Integer> quantities = new LinkedHashMap<>();
        if (!checkoutFromCart) {
            for (CheckoutItemInput item : request.items()) {
                int merged = quantities.merge(item.productId(), item.quantity(), Integer::sum);
                if (merged > MAX_ITEM_QUANTITY) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "Quantity cannot exceed " + MAX_ITEM_QUANTITY + " per item");
                }
            }
            return quantities;
        }
        CartSnapshot cart = cartClient.getCustomerCart(authorizationHeader);
        if (cart.items() == null || cart.items().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot checkout with an empty cart");
        }
        for (CartItemSnapshot item : cart.items()) {
            int merged = quantities.merge(item.productId(), item.quantity(), Integer::sum);
            if (merged > MAX_ITEM_QUANTITY) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Quantity cannot exceed " + MAX_ITEM_QUANTITY + " per item");
            }
        }
        return quantities;
    }

    private Page<SellerSubOrderResponse> mapSubOrderPage(Page<SellerSubOrderEntity> page) {
        List<UUID> subOrderIds = page.getContent().stream().map(SellerSubOrderEntity::getId).toList();
        Map<UUID, List<OrderItemResponse>> itemsBySub = subOrderIds.isEmpty()
                ? Map.of()
                : itemRepository.findAllBySellerSubOrderIdInOrderByCreatedAtAsc(subOrderIds).stream()
                        .collect(Collectors.groupingBy(
                                OrderItemEntity::getSellerSubOrderId,
                                Collectors.mapping(viewMapper::toItemResponse, Collectors.toList())
                        ));
        return page.map(sub -> viewMapper.toSubOrderResponse(sub, itemsBySub.getOrDefault(sub.getId(), List.of())));
    }

    private boolean isValidSellerTransition(SubOrderStatus current, SubOrderStatus target) {
        return switch (current) {
            case CONFIRMED -> target == SubOrderStatus.PACKING || target == SubOrderStatus.SHIPPED;
            case PACKING -> target == SubOrderStatus.SHIPPED;
            case SHIPPED -> target == SubOrderStatus.DELIVERED;
            case PENDING, DELIVERED, CANCELLED -> false;
        };
    }

    private void requireApprovedSeller(UUID sellerId) {
        if (sellerId == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Approved seller profile is required");
        }
    }

    private String hashCheckoutRequest(UUID userId, CheckoutRequest request) {
        try {
            CheckoutRequest canonical = new CheckoutRequest(
                    request.shippingAddressId(),
                    request.shippingAddress(),
                    request.items(),
                    request.paymentMethod(),
                    request.simulatedPaymentOutcome()
            );
            String serialized = userId + "|" + objectMapper.writeValueAsString(canonical);
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(serialized.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (JsonProcessingException | NoSuchAlgorithmException ex) {
            throw new IllegalStateException("Failed to hash checkout request", ex);
        }
    }

    private String writeJson(OrderResponse response) {
        try {
            return objectMapper.writeValueAsString(response);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize order response", ex);
        }
    }

    private String resolveCorrelationId() {
        String mdc = MDC.get(CorrelationIdFilter.MDC_KEY);
        return (mdc != null && !mdc.isBlank()) ? mdc : UUID.randomUUID().toString();
    }

    private record ResolvedAddress(
            String label,
            String recipientName,
            String phone,
            String line1,
            String line2,
            String city,
            String state,
            String postalCode,
            String country
    ) {
    }
}
