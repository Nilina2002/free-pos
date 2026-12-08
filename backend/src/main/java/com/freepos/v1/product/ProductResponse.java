package com.freepos.v1.product;

import java.math.BigDecimal;
import java.time.Instant;

public record ProductResponse(
        Long id,
        String name,
        String barcode,
        String description,
        BigDecimal price,
        Integer stockQuantity,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {
    public static ProductResponse from(Product p) {
        return new ProductResponse(
                p.getId(),
                p.getName(),
                p.getBarcode(),
                p.getDescription(),
                p.getPrice(),
                p.getStockQuantity(),
                p.isActive(),
                p.getCreatedAt(),
                p.getUpdatedAt()
        );
    }
}
