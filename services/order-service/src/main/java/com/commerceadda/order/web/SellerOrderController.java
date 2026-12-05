package com.commerceadda.order.web;

import com.commerceadda.order.domain.SubOrderStatus;
import com.commerceadda.order.security.AuthenticatedUser;
import com.commerceadda.order.service.OrderService;
import com.commerceadda.order.web.dto.OrderDtos.SellerSubOrderResponse;
import com.commerceadda.order.web.dto.OrderDtos.UpdateSubOrderStatusRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/seller/orders")
@PreAuthorize("hasRole('SELLER')")
public class SellerOrderController {

    private final OrderService orderService;

    public SellerOrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping
    public Page<SellerSubOrderResponse> listMySubOrders(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestParam(required = false) SubOrderStatus status,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return orderService.listSellerSubOrders(user.sellerId(), status, pageable);
    }

    @GetMapping("/{subOrderId}")
    public SellerSubOrderResponse getMySubOrder(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID subOrderId
    ) {
        return orderService.getSellerSubOrder(user.sellerId(), subOrderId);
    }

    @PatchMapping("/{subOrderId}/status")
    public SellerSubOrderResponse updateSubOrderStatus(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID subOrderId,
            @Valid @RequestBody UpdateSubOrderStatusRequest request
    ) {
        return orderService.updateSellerSubOrderStatus(user.sellerId(), subOrderId, request);
    }
}
