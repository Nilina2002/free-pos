package com.freepos.v1.shift;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** End-of-shift ("Z") report. While the shift is open the figures are live. */
public record ShiftReport(
        Long id,
        Shift.Status status,
        String openedBy,
        String closedBy,
        Instant openedAt,
        Instant closedAt,
        long saleCount,
        long returnCount,
        long voidedCount,
        BigDecimal grossSales,
        BigDecimal refunds,
        BigDecimal netSales,
        BigDecimal cardSales,
        BigDecimal cardRefunds,
        BigDecimal openingFloat,
        BigDecimal cashSales,
        BigDecimal cashRefunds,
        BigDecimal payIns,
        BigDecimal payOuts,
        BigDecimal expectedCash,
        BigDecimal countedCash,
        /* counted - expected: negative means cash is short. Null while open. */
        BigDecimal variance,
        String closingNote,
        List<Movement> cashMovements
) {
    public record Movement(Long id, CashMovement.Type type, BigDecimal amount, String reason, Instant createdAt) {}
}
