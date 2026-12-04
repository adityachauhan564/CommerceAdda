package com.commerceadda.cart.service;

import com.commerceadda.cart.client.CatalogClient;
import com.commerceadda.cart.client.CatalogClient.ProductSnapshot;
import com.commerceadda.cart.client.InventoryClient;
import com.commerceadda.cart.client.InventoryClient.InventorySnapshot;
import com.commerceadda.cart.domain.CartEntity;
import com.commerceadda.cart.domain.CartItemEntity;
import com.commerceadda.cart.exception.ApiException;
import com.commerceadda.cart.repository.CartItemRepository;
import com.commerceadda.cart.repository.CartRepository;
import com.commerceadda.cart.web.dto.CartDtos.AddCartItemRequest;
import com.commerceadda.cart.web.dto.CartDtos.CartItemResponse;
import com.commerceadda.cart.web.dto.CartDtos.CartResponse;
import com.commerceadda.cart.web.dto.CartDtos.CartValidationIssue;
import com.commerceadda.cart.web.dto.CartDtos.CartValidationResponse;
import com.commerceadda.cart.web.dto.CartDtos.SellerCartGroup;
import com.commerceadda.cart.web.dto.CartDtos.UpdateCartItemRequest;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class CartService {

    private static final int MAX_ITEM_QUANTITY = 99;
    private static final String DEFAULT_CURRENCY = "INR";

    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final CatalogClient catalogClient;
    private final InventoryClient inventoryClient;
    private final TransactionTemplate writeTx;
    private final TransactionTemplate readTx;

    public CartService(
            CartRepository cartRepository,
            CartItemRepository cartItemRepository,
            CatalogClient catalogClient,
            InventoryClient inventoryClient,
            PlatformTransactionManager transactionManager
    ) {
        this.cartRepository = cartRepository;
        this.cartItemRepository = cartItemRepository;
        this.catalogClient = catalogClient;
        this.inventoryClient = inventoryClient;
        this.writeTx = new TransactionTemplate(transactionManager);
        this.readTx = new TransactionTemplate(transactionManager);
        this.readTx.setReadOnly(true);
    }

    public CartResponse getCart(UUID userId) {
        CartSnapshot snapshot = loadOrCreateSnapshot(userId);
        return enrichCart(snapshot);
    }

    public CartResponse addItem(UUID userId, AddCartItemRequest request) {
        CartSnapshot before = loadOrCreateSnapshot(userId);
        int currentQty = before.items().stream()
                .filter(i -> i.productId().equals(request.productId()))
                .mapToInt(StoredCartItem::quantity)
                .findFirst()
                .orElse(0);
        int candidateTotal = currentQty + request.quantity();
        if (candidateTotal > MAX_ITEM_QUANTITY) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Quantity cannot exceed " + MAX_ITEM_QUANTITY + " per item");
        }

        // Fetch catalog and stock synchronously outside DB lock/transaction.
        catalogClient.getActiveProduct(request.productId());
        InventorySnapshot stock = inventoryClient.getAvailability(request.productId());

        CartSnapshot updated = writeTx.execute(status -> {
            CartEntity cart = cartRepository.findForUpdateByUserId(userId)
                    .orElseGet(() -> cartRepository.saveAndFlush(new CartEntity(UUID.randomUUID(), userId)));
            Optional<CartItemEntity> existingOpt = cartItemRepository.findByCartIdAndProductId(cart.getId(), request.productId());
            int existingQty = existingOpt.map(CartItemEntity::getQuantity).orElse(0);
            int targetQty = existingQty + request.quantity();
            if (targetQty > MAX_ITEM_QUANTITY) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Quantity cannot exceed " + MAX_ITEM_QUANTITY + " per item");
            }
            if (stock.availableQty() < targetQty) {
                throw new ApiException(
                        HttpStatus.CONFLICT,
                        "Insufficient stock for product %s: requested=%d, available=%d"
                                .formatted(request.productId(), targetQty, stock.availableQty())
                );
            }
            if (existingOpt.isPresent()) {
                existingOpt.get().setQuantity(targetQty);
            } else {
                CartItemEntity item = new CartItemEntity(UUID.randomUUID(), cart, request.productId(), targetQty);
                cartItemRepository.save(item);
            }
            cart.touch();
            cartRepository.saveAndFlush(cart);
            return snapshotFromEntity(cartRepository.findWithItemsByUserId(userId).orElseThrow());
        });

        return enrichCart(Objects.requireNonNull(updated));
    }

    public CartResponse updateItemQuantity(UUID userId, UUID productId, UpdateCartItemRequest request) {
        catalogClient.getActiveProduct(productId);
        InventorySnapshot stock = inventoryClient.getAvailability(productId);
        if (stock.availableQty() < request.quantity()) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Insufficient stock for product %s: requested=%d, available=%d"
                            .formatted(productId, request.quantity(), stock.availableQty())
            );
        }

        CartSnapshot updated = writeTx.execute(status -> {
            CartEntity cart = cartRepository.findForUpdateByUserId(userId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Cart not found"));
            CartItemEntity item = cartItemRepository.findByCartIdAndProductId(cart.getId(), productId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Cart item not found: " + productId));
            item.setQuantity(request.quantity());
            cartItemRepository.save(item);
            cart.touch();
            cartRepository.saveAndFlush(cart);
            return snapshotFromEntity(cartRepository.findWithItemsByUserId(userId).orElseThrow());
        });

        return enrichCart(Objects.requireNonNull(updated));
    }

    public CartResponse removeItem(UUID userId, UUID productId) {
        CartSnapshot updated = writeTx.execute(status -> {
            CartEntity cart = cartRepository.findForUpdateByUserId(userId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Cart not found"));
            CartItemEntity item = cartItemRepository.findByCartIdAndProductId(cart.getId(), productId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Cart item not found: " + productId));
            cart.getItems().remove(item);
            cartItemRepository.delete(item);
            cart.touch();
            cartRepository.saveAndFlush(cart);
            return snapshotFromEntity(cartRepository.findWithItemsByUserId(userId).orElseThrow());
        });

        return enrichCart(Objects.requireNonNull(updated));
    }

    public void clearCart(UUID userId) {
        writeTx.executeWithoutResult(status -> cartRepository.findForUpdateByUserId(userId).ifPresent(cart -> {
            cart.getItems().clear();
            cartItemRepository.deleteByCartId(cart.getId());
            cart.touch();
            cartRepository.saveAndFlush(cart);
        }));
    }

    public CartValidationResponse validateCart(UUID userId) {
        CartResponse cart = getCart(userId);
        List<CartValidationIssue> issues = new ArrayList<>();

        if (cart.items().isEmpty()) {
            issues.add(new CartValidationIssue(
                    null,
                    "EMPTY_CART",
                    "Cart is empty and cannot proceed to checkout",
                    0,
                    0
            ));
            return new CartValidationResponse(false, cart, issues);
        }

        for (CartItemResponse item : cart.items()) {
            if ("Unavailable product".equals(item.title()) && item.sellerId() == null) {
                issues.add(new CartValidationIssue(
                        item.productId(),
                        "PRODUCT_UNAVAILABLE",
                        "Product is inactive or no longer exists",
                        item.quantity(),
                        0
                ));
            } else if (item.availableQty() < item.quantity()) {
                issues.add(new CartValidationIssue(
                        item.productId(),
                        "INSUFFICIENT_STOCK",
                        "Requested quantity exceeds available stock",
                        item.quantity(),
                        item.availableQty()
                ));
            }
        }

        return new CartValidationResponse(issues.isEmpty(), cart, issues);
    }

    private CartSnapshot loadOrCreateSnapshot(UUID userId) {
        Optional<CartSnapshot> existing = readTx.execute(status ->
                cartRepository.findWithItemsByUserId(userId).map(this::snapshotFromEntity));
        if (existing != null && existing.isPresent()) {
            return existing.get();
        }
        try {
            CartSnapshot created = writeTx.execute(status ->
                    cartRepository.findWithItemsByUserId(userId)
                            .map(this::snapshotFromEntity)
                            .orElseGet(() -> {
                                CartEntity entity = cartRepository.saveAndFlush(new CartEntity(UUID.randomUUID(), userId));
                                return snapshotFromEntity(entity);
                            }));
            return Objects.requireNonNull(created);
        } catch (DataIntegrityViolationException concurrentInsert) {
            Optional<CartSnapshot> retry = readTx.execute(status ->
                    cartRepository.findWithItemsByUserId(userId).map(this::snapshotFromEntity));
            if (retry != null && retry.isPresent()) {
                return retry.get();
            }
            throw concurrentInsert;
        }
    }

    private CartSnapshot snapshotFromEntity(CartEntity cart) {
        List<StoredCartItem> items = cart.getItems().stream()
                .map(i -> new StoredCartItem(i.getProductId(), i.getQuantity()))
                .toList();
        return new CartSnapshot(cart.getId(), cart.getUserId(), cart.getUpdatedAt(), items);
    }

    private CartResponse enrichCart(CartSnapshot snapshot) {
        if (snapshot.items().isEmpty()) {
            return new CartResponse(
                    snapshot.cartId(),
                    snapshot.userId(),
                    DEFAULT_CURRENCY,
                    0,
                    0,
                    BigDecimal.ZERO,
                    List.of(),
                    List.of(),
                    snapshot.updatedAt()
            );
        }

        List<UUID> productIds = snapshot.items().stream().map(StoredCartItem::productId).toList();
        Map<UUID, ProductSnapshot> productsById = catalogClient.getActiveProductsBatch(productIds);
        Map<UUID, InventorySnapshot> inventoryById = inventoryClient.getAvailabilityBatch(productIds);

        List<CartItemResponse> enrichedItems = new ArrayList<>();
        Map<UUID, List<CartItemResponse>> groupedBySeller = new LinkedHashMap<>();
        int totalQuantity = 0;
        BigDecimal grandTotal = BigDecimal.ZERO;
        String cartCurrency = null;

        for (StoredCartItem stored : snapshot.items()) {
            ProductSnapshot product = productsById.get(stored.productId());
            InventorySnapshot stock = inventoryById.getOrDefault(
                    stored.productId(),
                    new InventorySnapshot(stored.productId(), null, null, 0, 0, false)
            );
            int availableQty = Math.max(0, stock.availableQty());
            boolean inStock = stock.inStock() && availableQty > 0;

            CartItemResponse line;
            if (product == null) {
                line = new CartItemResponse(
                        stored.productId(),
                        null,
                        null,
                        "Unavailable product",
                        null,
                        null,
                        BigDecimal.ZERO,
                        DEFAULT_CURRENCY,
                        stored.quantity(),
                        0,
                        false,
                        false,
                        BigDecimal.ZERO
                );
            } else {
                BigDecimal unitPrice = product.price() != null ? product.price() : BigDecimal.ZERO;
                String itemCurrency = (product.currency() != null && !product.currency().isBlank())
                        ? product.currency()
                        : DEFAULT_CURRENCY;
                if (cartCurrency == null) {
                    cartCurrency = itemCurrency;
                }
                BigDecimal lineTotal = unitPrice.multiply(BigDecimal.valueOf(stored.quantity()));
                boolean availableForCheckout = product.active() && availableQty >= stored.quantity();
                line = new CartItemResponse(
                        product.id(),
                        product.sellerId(),
                        product.sku(),
                        product.title(),
                        product.slug(),
                        product.primaryImageUrl(),
                        unitPrice,
                        itemCurrency,
                        stored.quantity(),
                        availableQty,
                        inStock,
                        availableForCheckout,
                        lineTotal
                );
                grandTotal = grandTotal.add(lineTotal);
                groupedBySeller.computeIfAbsent(product.sellerId(), k -> new ArrayList<>()).add(line);
            }

            totalQuantity += stored.quantity();
            enrichedItems.add(line);
        }

        List<SellerCartGroup> sellerGroups = groupedBySeller.entrySet().stream()
                .map(entry -> {
                    BigDecimal subtotal = entry.getValue().stream()
                            .map(CartItemResponse::lineTotal)
                            .reduce(BigDecimal.ZERO, BigDecimal::add);
                    return new SellerCartGroup(entry.getKey(), subtotal, List.copyOf(entry.getValue()));
                })
                .toList();

        return new CartResponse(
                snapshot.cartId(),
                snapshot.userId(),
                cartCurrency != null ? cartCurrency : DEFAULT_CURRENCY,
                enrichedItems.size(),
                totalQuantity,
                grandTotal,
                sellerGroups,
                List.copyOf(enrichedItems),
                snapshot.updatedAt()
        );
    }

    private record StoredCartItem(UUID productId, int quantity) {
    }

    private record CartSnapshot(UUID cartId, UUID userId, Instant updatedAt, List<StoredCartItem> items) {
    }
}
