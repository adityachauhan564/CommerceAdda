package com.commerceadda.order.web;

import com.commerceadda.order.domain.OrderStatus;
import com.commerceadda.order.security.AuthenticatedUser;
import com.commerceadda.order.service.OrderService;
import com.commerceadda.order.web.dto.OrderDtos.OrderResponse;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/orders")
@PreAuthorize("hasAnyRole('ADMIN', 'OPERATIONS')")
public class AdminOrderController {

    private final OrderService orderService;

    public AdminOrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping
    public Page<OrderResponse> listAllOrders(
            @RequestParam(required = false) OrderStatus status,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return orderService.listAdminOrders(status, pageable);
    }

    @GetMapping("/{orderId}")
    public OrderResponse getOrderDetail(@PathVariable UUID orderId) {
        return orderService.getAdminOrder(orderId);
    }

    @PostMapping("/{orderId}/reconcile")
    public OrderResponse reconcileOrder(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID orderId
    ) {
        return orderService.reconcileOrder(orderId, user.userId());
    }
}
