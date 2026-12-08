package com.freepos.v1.sale;

import java.math.BigDecimal;

/** Money totals for a time window — shared by the daily summary and shift reports. */
public record SaleTotals(
        long saleCount,
        long voidedCount,
        long returnCount,
        BigDecimal gross,
        BigDecimal cashSales,
        BigDecimal cardSales,
        BigDecimal cashRefunds,
        BigDecimal cardRefunds
) {
    public BigDecimal refunds() { return cashRefunds.add(cardRefunds); }
    public BigDecimal net() { return gross.subtract(refunds()); }
}
