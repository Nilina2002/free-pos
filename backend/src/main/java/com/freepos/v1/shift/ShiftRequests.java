package com.freepos.v1.shift;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public final class ShiftRequests {
    private ShiftRequests() {}

    public record Open(
            @NotNull(message = "Opening float is required")
            @DecimalMin(value = "0.00", message = "Float cannot be negative")
            @Digits(integer = 10, fraction = 2, message = "At most 2 decimal places")
            BigDecimal openingFloat,
            Long cashierId) {}

    public record Close(
            @NotNull(message = "Counted cash is required")
            @DecimalMin(value = "0.00", message = "Counted cash cannot be negative")
            @Digits(integer = 10, fraction = 2, message = "At most 2 decimal places")
            BigDecimal countedCash,
            @Size(max = 300, message = "Note must be at most 300 characters") String note,
            Long cashierId) {}

    public record Cash(
            @NotNull(message = "Type is required") CashMovement.Type type,
            @NotNull(message = "Amount is required")
            @DecimalMin(value = "0.01", message = "Amount must be more than zero")
            @Digits(integer = 10, fraction = 2, message = "At most 2 decimal places")
            BigDecimal amount,
            @NotBlank(message = "Reason is required")
            @Size(max = 200, message = "Reason must be at most 200 characters") String reason) {}
}
