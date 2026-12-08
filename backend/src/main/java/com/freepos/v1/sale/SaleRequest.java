package com.freepos.v1.sale;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.List;

public record SaleRequest(
        @NotEmpty(message = "A sale needs at least one item")
        List<@Valid Item> items,

        @DecimalMin(value = "0.00", message = "Discount cannot be negative")
        @Digits(integer = 10, fraction = 2, message = "Discount can have at most 2 decimal places")
        BigDecimal discount,

        @NotNull(message = "Payment method is required")
        Sale.PaymentMethod paymentMethod,

        /* Cash handed over (CASH and SPLIT). */
        @DecimalMin(value = "0.00", message = "Amount tendered cannot be negative")
        @Digits(integer = 10, fraction = 2, message = "Amount tendered can have at most 2 decimal places")
        BigDecimal amountTendered,

        /* Portion charged to card (SPLIT only). */
        @DecimalMin(value = "0.00", message = "Card amount cannot be negative")
        @Digits(integer = 10, fraction = 2, message = "Card amount can have at most 2 decimal places")
        BigDecimal cardAmount,

        Long cashierId
) {
    public record Item(
            @NotNull(message = "Product is required") Long productId,
            @NotNull(message = "Quantity is required") @Positive(message = "Quantity must be at least 1") Integer quantity
    ) {}
}
