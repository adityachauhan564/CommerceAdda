package com.commerceadda.order.service;

import com.commerceadda.order.client.CatalogClient.ProductSnapshot;
import com.commerceadda.order.config.OrderProperties;
import com.commerceadda.order.exception.ApiException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class OrderPricingService {

    private static final String DEFAULT_CURRENCY = "INR";

    private final OrderProperties properties;

    public OrderPricingService(OrderProperties properties) {
        this.properties = properties;
    }

    public PricedOrderBreakdown priceOrder(
            Map<UUID, Integer> requestedQuantities,
            Map<UUID, ProductSnapshot> productsById
    ) {
        if (requestedQuantities.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Order must contain at least one item");
        }

        Map<UUID, List<PricedLine>> linesBySeller = new LinkedHashMap<>();
        String currency = null;

        for (Map.Entry<UUID, Integer> entry : requestedQuantities.entrySet()) {
            UUID productId = entry.getKey();
            int qty = entry.getValue();
            ProductSnapshot product = productsById.get(productId);
            if (product == null || !product.active()) {
                throw new ApiException(HttpStatus.CONFLICT, "Product is missing or inactive: " + productId);
            }
            String itemCurrency = (product.currency() != null && !product.currency().isBlank())
                    ? product.currency()
                    : DEFAULT_CURRENCY;
            if (currency == null) {
                currency = itemCurrency;
            } else if (!currency.equals(itemCurrency)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Mixed currencies are not supported in a single order");
            }

            BigDecimal unitPrice = product.price().setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineTotal = unitPrice.multiply(BigDecimal.valueOf(qty)).setScale(2, RoundingMode.HALF_UP);

            linesBySeller.computeIfAbsent(product.sellerId(), ignored -> new ArrayList<>())
                    .add(new PricedLine(
                            product.id(),
                            product.sellerId(),
                            product.sku(),
                            product.title(),
                            product.slug(),
                            product.primaryImageUrl(),
                            unitPrice,
                            itemCurrency,
                            qty,
                            lineTotal
                    ));
        }

        List<PricedSellerGroup> sellerGroups = new ArrayList<>();
        BigDecimal totalSubtotal = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalTax = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalShipping = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal grandTotal = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        for (Map.Entry<UUID, List<PricedLine>> entry : linesBySeller.entrySet()) {
            UUID sellerId = entry.getKey();
            List<PricedLine> sellerLines = entry.getValue();

            BigDecimal sellerSubtotal = sellerLines.stream()
                    .map(PricedLine::lineTotal)
                    .reduce(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), BigDecimal::add);

            BigDecimal sellerTax = sellerSubtotal.multiply(properties.taxRate())
                    .setScale(2, RoundingMode.HALF_UP);

            BigDecimal sellerShipping = sellerSubtotal.compareTo(properties.freeShippingThreshold()) >= 0
                    ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                    : properties.flatShippingFee().setScale(2, RoundingMode.HALF_UP);

            BigDecimal sellerTotal = sellerSubtotal.add(sellerTax).add(sellerShipping);

            sellerGroups.add(new PricedSellerGroup(
                    sellerId,
                    sellerSubtotal,
                    sellerTax,
                    sellerShipping,
                    sellerTotal,
                    List.copyOf(sellerLines)
            ));

            totalSubtotal = totalSubtotal.add(sellerSubtotal);
            totalTax = totalTax.add(sellerTax);
            totalShipping = totalShipping.add(sellerShipping);
            grandTotal = grandTotal.add(sellerTotal);
        }

        return new PricedOrderBreakdown(
                currency != null ? currency : DEFAULT_CURRENCY,
                totalSubtotal,
                totalTax,
                totalShipping,
                grandTotal,
                List.copyOf(sellerGroups)
        );
    }

    public record PricedLine(
            UUID productId,
            UUID sellerId,
            String sku,
            String title,
            String slug,
            String imageUrl,
            BigDecimal unitPrice,
            String currency,
            int quantity,
            BigDecimal lineTotal
    ) {
    }

    public record PricedSellerGroup(
            UUID sellerId,
            BigDecimal subtotalAmount,
            BigDecimal taxAmount,
            BigDecimal shippingAmount,
            BigDecimal totalAmount,
            List<PricedLine> lines
    ) {
    }

    public record PricedOrderBreakdown(
            String currency,
            BigDecimal subtotalAmount,
            BigDecimal taxAmount,
            BigDecimal shippingAmount,
            BigDecimal totalAmount,
            List<PricedSellerGroup> sellerGroups
    ) {
    }
}
