package com.commerceadda.order.service;

import com.commerceadda.order.client.CatalogClient.ProductSnapshot;
import com.commerceadda.order.config.OrderProperties;
import com.commerceadda.order.exception.ApiException;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderPricingServiceTest {

    private final OrderPricingService pricingService = new OrderPricingService(new OrderProperties(
            new BigDecimal("0.18"),
            new BigDecimal("999.00"),
            new BigDecimal("49.00"),
            24,
            30,
            30000,
            10
    ));

    @Test
    void calculatesMultiSellerTotalsShippingThresholdAndParentInvariant() {
        UUID sellerA = UUID.randomUUID();
        UUID sellerB = UUID.randomUUID();
        UUID prodA = UUID.randomUUID();
        UUID prodB = UUID.randomUUID();

        Map<UUID, Integer> quantities = new LinkedHashMap<>();
        quantities.put(prodA, 2); // 2 * 600 = 1200.00 (>= 999 -> free shipping, tax 216.00, total 1416.00)
        quantities.put(prodB, 1); // 1 * 500 = 500.00 (< 999 -> shipping 49.00, tax 90.00, total 639.00)

        Map<UUID, ProductSnapshot> catalog = Map.of(
                prodA, new ProductSnapshot(prodA, sellerA, "SKU-A", "Prod A", "prod-a", new BigDecimal("600.00"), "INR", true, List.of()),
                prodB, new ProductSnapshot(prodB, sellerB, "SKU-B", "Prod B", "prod-b", new BigDecimal("500.00"), "INR", true, List.of())
        );

        var breakdown = pricingService.priceOrder(quantities, catalog);

        assertThat(breakdown.sellerGroups()).hasSize(2);
        assertThat(breakdown.subtotalAmount()).isEqualByComparingTo("1700.00");
        assertThat(breakdown.taxAmount()).isEqualByComparingTo("306.00");
        assertThat(breakdown.shippingAmount()).isEqualByComparingTo("49.00");
        assertThat(breakdown.totalAmount()).isEqualByComparingTo("2055.00");

        BigDecimal summedSubTotals = breakdown.sellerGroups().stream()
                .map(OrderPricingService.PricedSellerGroup::totalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(summedSubTotals).isEqualByComparingTo(breakdown.totalAmount());
    }

    @Test
    void rejectsInactiveOrMissingProductsAndMixedCurrencies() {
        UUID prod = UUID.randomUUID();
        UUID prod2 = UUID.randomUUID();
        UUID seller = UUID.randomUUID();

        assertThatThrownBy(() -> pricingService.priceOrder(Map.of(prod, 1), Map.of()))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));

        Map<UUID, Integer> mixedQty = new LinkedHashMap<>();
        mixedQty.put(prod, 1);
        mixedQty.put(prod2, 1);
        Map<UUID, ProductSnapshot> mixedCatalog = Map.of(
                prod, new ProductSnapshot(prod, seller, "S1", "P1", "p1", new BigDecimal("100.00"), "INR", true, List.of()),
                prod2, new ProductSnapshot(prod2, seller, "S2", "P2", "p2", new BigDecimal("10.00"), "USD", true, List.of())
        );

        assertThatThrownBy(() -> pricingService.priceOrder(mixedQty, mixedCatalog))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    }
}
