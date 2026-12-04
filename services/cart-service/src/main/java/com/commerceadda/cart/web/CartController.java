package com.commerceadda.cart.web;

import com.commerceadda.cart.security.AuthenticatedUser;
import com.commerceadda.cart.service.CartService;
import com.commerceadda.cart.web.dto.CartDtos.AddCartItemRequest;
import com.commerceadda.cart.web.dto.CartDtos.CartResponse;
import com.commerceadda.cart.web.dto.CartDtos.CartValidationResponse;
import com.commerceadda.cart.web.dto.CartDtos.UpdateCartItemRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/cart")
public class CartController {

    private final CartService cartService;

    public CartController(CartService cartService) {
        this.cartService = cartService;
    }

    @GetMapping
    public CartResponse getCart(@AuthenticationPrincipal AuthenticatedUser user) {
        return cartService.getCart(user.userId());
    }

    @PostMapping("/items")
    public CartResponse addItem(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody AddCartItemRequest request
    ) {
        return cartService.addItem(user.userId(), request);
    }

    @PutMapping("/items/{productId}")
    public CartResponse updateItemQuantity(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID productId,
            @Valid @RequestBody UpdateCartItemRequest request
    ) {
        return cartService.updateItemQuantity(user.userId(), productId, request);
    }

    @DeleteMapping("/items/{productId}")
    public CartResponse removeItem(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID productId
    ) {
        return cartService.removeItem(user.userId(), productId);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clearCart(@AuthenticationPrincipal AuthenticatedUser user) {
        cartService.clearCart(user.userId());
    }

    @PostMapping("/validate")
    public CartValidationResponse validateCart(@AuthenticationPrincipal AuthenticatedUser user) {
        return cartService.validateCart(user.userId());
    }
}
