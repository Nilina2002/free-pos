package com.freepos.v1.stock;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * RECEIVE: quantity is the number of units delivered (must be positive).
 * ADJUST:  quantity is the signed correction, e.g. -2 for breakage.
 */
public record StockAdjustRequest(
        @NotNull(message = "Type is required") StockMovement.Type type,
        @NotNull(message = "Quantity is required") Integer quantity,
        @Size(max = 200, message = "Reason must be at most 200 characters") String reason
) {}
