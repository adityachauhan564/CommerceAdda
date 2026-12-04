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
import com.commerceadda.cart.web.dto.CartDtos.CartValidationResponse;
import com.commerceadda.cart.web.dto.CartDtos.UpdateCartItemRequest;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
class CartServiceUnitTest {

    @Mock
    private CartRepository cartRepository;

    @Mock
    private CartItemRepository cartItemRepository;

    @Mock
    private CatalogClient catalogClient;

    @Mock
    private InventoryClient inventoryClient;

    @Mock
    private PlatformTransactionManager transactionManager;

    private CartService cartService;

    @BeforeEach
    void setUp() {
        lenient().when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        cartService = new CartService(cartRepository, cartItemRepository, catalogClient, inventoryClient, transactionManager);
    }

    @Test
    void addItemRejectsMaxQuantityOverflowAndInsufficientStock() {
        UUID userId = UUID.randomUUID();
        UUID cartId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        UUID sellerId = UUID.randomUUID();

        CartEntity cart = new CartEntity(cartId, userId);
        cart.getItems().add(new CartItemEntity(UUID.randomUUID(), cart, productId, 95));
        when(cartRepository.findWithItemsByUserId(userId)).thenReturn(Optional.of(cart));

        assertThatThrownBy(() -> cartService.addItem(userId, new AddCartItemRequest(productId, 10)))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));

        CartEntity smallCart = new CartEntity(cartId, userId);
        when(cartRepository.findWithItemsByUserId(userId)).thenReturn(Optional.of(smallCart));
        when(cartRepository.findForUpdateByUserId(userId)).thenReturn(Optional.of(smallCart));
        when(cartItemRepository.findByCartIdAndProductId(cartId, productId)).thenReturn(Optional.empty());
        when(catalogClient.getActiveProduct(productId)).thenReturn(
                new ProductSnapshot(productId, sellerId, "SKU-1", "Item", "item", new BigDecimal("100.00"), "INR", true, List.of()));
        when(inventoryClient.getAvailability(productId)).thenReturn(
                new InventorySnapshot(productId, sellerId, "SKU-1", 2, 0, true));

        assertThatThrownBy(() -> cartService.addItem(userId, new AddCartItemRequest(productId, 5)))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void updateItemQuantityRejectsMissingItemOrInsufficientStock() {
        UUID userId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        UUID sellerId = UUID.randomUUID();

        when(catalogClient.getActiveProduct(productId)).thenReturn(
                new ProductSnapshot(productId, sellerId, "SKU-1", "Item", "item", new BigDecimal("100.00"), "INR", true, List.of()));
        when(inventoryClient.getAvailability(productId)).thenReturn(
                new InventorySnapshot(productId, sellerId, "SKU-1", 3, 0, true));

        assertThatThrownBy(() -> cartService.updateItemQuantity(userId, productId, new UpdateCartItemRequest(5)))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));

        when(cartRepository.findForUpdateByUserId(userId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> cartService.updateItemQuantity(userId, productId, new UpdateCartItemRequest(2)))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void validateCartFlagsEmptyUnavailableAndInsufficientStockItems() {
        UUID userId = UUID.randomUUID();
        UUID cartId = UUID.randomUUID();
        UUID activeLowStock = UUID.randomUUID();
        UUID discontinuedProduct = UUID.randomUUID();
        UUID sellerId = UUID.randomUUID();

        CartEntity emptyCart = new CartEntity(cartId, userId);
        when(cartRepository.findWithItemsByUserId(userId)).thenReturn(Optional.of(emptyCart));

        CartValidationResponse emptyValidation = cartService.validateCart(userId);
        assertThat(emptyValidation.valid()).isFalse();
        assertThat(emptyValidation.issues()).extracting("code").containsExactly("EMPTY_CART");

        CartEntity populated = new CartEntity(cartId, userId);
        populated.getItems().add(new CartItemEntity(UUID.randomUUID(), populated, activeLowStock, 5));
        populated.getItems().add(new CartItemEntity(UUID.randomUUID(), populated, discontinuedProduct, 1));
        when(cartRepository.findWithItemsByUserId(userId)).thenReturn(Optional.of(populated));

        when(catalogClient.getActiveProductsBatch(List.of(activeLowStock, discontinuedProduct))).thenReturn(Map.of(
                activeLowStock,
                new ProductSnapshot(activeLowStock, sellerId, "SKU-A", "Active Item", "active-item", new BigDecimal("500.00"), "INR", true, List.of())
        ));
        when(inventoryClient.getAvailabilityBatch(List.of(activeLowStock, discontinuedProduct))).thenReturn(Map.of(
                activeLowStock,
                new InventorySnapshot(activeLowStock, sellerId, "SKU-A", 2, 0, true)
        ));

        CartValidationResponse validation = cartService.validateCart(userId);
        assertThat(validation.valid()).isFalse();
        assertThat(validation.issues()).extracting("code")
                .containsExactly("INSUFFICIENT_STOCK", "PRODUCT_UNAVAILABLE");
    }
}
