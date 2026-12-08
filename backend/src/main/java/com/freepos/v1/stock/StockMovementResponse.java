package com.freepos.v1.stock;

import java.time.Instant;

public record StockMovementResponse(
        Long id, StockMovement.Type type, int quantityChange, int balanceAfter,
        String reason, String reference, Instant createdAt) {
    public static StockMovementResponse from(StockMovement m) {
        return new StockMovementResponse(m.getId(), m.getType(), m.getQuantityChange(), m.getBalanceAfter(),
                m.getReason(), m.getReference(), m.getCreatedAt());
    }
}
