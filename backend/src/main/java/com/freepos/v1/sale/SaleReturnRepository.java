package com.freepos.v1.sale;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;

public interface SaleReturnRepository extends JpaRepository<SaleReturn, Long> {

    @Query("""
            select coalesce(sum(r.amount), 0) from SaleReturn r
            where r.refundMethod = :method and r.createdAt >= :from and r.createdAt < :to
            """)
    BigDecimal sumByMethod(@Param("method") Sale.PaymentMethod method,
                           @Param("from") Instant from,
                           @Param("to") Instant to);

    long countByCreatedAtGreaterThanEqualAndCreatedAtLessThan(Instant from, Instant to);
}
