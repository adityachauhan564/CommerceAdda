package com.commerceadda.order.domain;

public enum OrderStatus {
    PENDING,
    INVENTORY_RESERVED,
    PAYMENT_PENDING,
    PAYMENT_UNKNOWN,
    CONFIRMED,
    COMPENSATING,
    CANCELLED
}
