package com.freepos.v1.sale;

import java.math.BigDecimal;
import java.time.LocalDate;

public record SalesSummary(
        LocalDate date,
        long saleCount,
        BigDecimal grossTotal,
        BigDecimal refundTotal,
        BigDecimal netTotal,
        /* Net cash taken (cash sales minus cash refunds). */
        BigDecimal cashTotal,
        /* Net card taken (card sales minus card refunds). */
        BigDecimal cardTotal,
        BigDecimal averageSale,
        long returnCount,
        long voidedCount
) {}
