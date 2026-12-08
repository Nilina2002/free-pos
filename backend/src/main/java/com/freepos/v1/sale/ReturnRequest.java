package com.freepos.v1.sale;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

public record ReturnRequest(
        @NotEmpty(message = "Choose at least one item to return")
        List<@Valid Line> lines,

        /* CASH or CARD; defaults to card for card sales, cash otherwise. */
        Sale.PaymentMethod refundMethod,

        @Size(max = 200, message = "Reason must be at most 200 characters")
        String reason,

        Long cashierId
) {
    public record Line(
            @NotNull(message = "Item is required") Long itemId,
            @NotNull(message = "Quantity is required") @Positive(message = "Quantity must be at least 1") Integer quantity
    ) {}
}
