package com.freepos.v1.sale;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record SaleResponse(
        Long id,
        Long cashierId,
        String cashierName,
        List<Line> items,
        List<Return> returns,
        int itemCount,
        BigDecimal subtotal,
        BigDecimal discount,
        BigDecimal total,
        Sale.PaymentMethod paymentMethod,
        BigDecimal amountTendered,
        BigDecimal cashAmount,
        BigDecimal cardAmount,
        BigDecimal changeDue,
        BigDecimal refundedTotal,
        Sale.Status status,
        Instant createdAt,
        Instant voidedAt
) {
    public record Line(Long itemId, Long productId, String productName, BigDecimal unitPrice,
                       int quantity, int returnedQuantity, BigDecimal lineTotal) {
        static Line from(SaleItem i) {
            return new Line(i.getId(), i.getProduct().getId(), i.getProductName(), i.getUnitPrice(),
                    i.getQuantity(), i.getReturnedQuantity(), i.getLineTotal());
        }
    }

    public record Return(Long id, Instant createdAt, BigDecimal amount, Sale.PaymentMethod refundMethod,
                         String reason, List<ReturnLine> lines) {
        static Return from(SaleReturn r) {
            return new Return(r.getId(), r.getCreatedAt(), r.getAmount(), r.getRefundMethod(), r.getReason(),
                    r.getLines().stream()
                            .map(l -> new ReturnLine(l.getSaleItem().getProductName(), l.getQuantity(), l.getAmount()))
                            .toList());
        }
    }

    public record ReturnLine(String productName, int quantity, BigDecimal amount) {}

    /** Full sale including line items and returns (collections must be loadable). */
    public static SaleResponse detailed(Sale s) {
        List<Line> lines = s.getItems().stream().map(Line::from).toList();
        List<Return> returns = s.getReturns().stream().map(Return::from).toList();
        int count = lines.stream().mapToInt(Line::quantity).sum();
        return build(s, lines, returns, count);
    }

    /** List view without line items. */
    public static SaleResponse summary(Sale s) {
        return build(s, List.of(), List.of(), 0);
    }

    private static SaleResponse build(Sale s, List<Line> lines, List<Return> returns, int count) {
        return new SaleResponse(
                s.getId(),
                s.getCashier() == null ? null : s.getCashier().getId(),
                s.getCashier() == null ? null : s.getCashier().getName(),
                lines, returns, count,
                s.getSubtotal(), s.getDiscount(), s.getTotal(),
                s.getPaymentMethod(), s.getAmountTendered(), s.getCashAmount(), s.getCardAmount(), s.getChangeDue(),
                s.getRefundedTotal(), s.getStatus(), s.getCreatedAt(), s.getVoidedAt());
    }
}
