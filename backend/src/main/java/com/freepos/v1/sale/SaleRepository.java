package com.freepos.v1.sale;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface SaleRepository extends JpaRepository<Sale, Long> {

    @EntityGraph(attributePaths = {"items", "cashier"})
    @Query("select s from Sale s where s.id = :id")
    Optional<Sale> findDetailedById(@Param("id") Long id);

    @EntityGraph(attributePaths = {"cashier"})
    Page<Sale> findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(Instant from, Instant to, Pageable pageable);

    long countByStatusAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(Sale.Status status, Instant from, Instant to);

    @Query("""
            select coalesce(sum(s.total), 0) from Sale s
            where s.status = :status and s.createdAt >= :from and s.createdAt < :to
            """)
    BigDecimal sumTotal(@Param("status") Sale.Status status, @Param("from") Instant from, @Param("to") Instant to);

    @Query("""
            select coalesce(sum(s.cashAmount), 0) from Sale s
            where s.status = :status and s.createdAt >= :from and s.createdAt < :to
            """)
    BigDecimal sumCash(@Param("status") Sale.Status status, @Param("from") Instant from, @Param("to") Instant to);

    @Query("""
            select coalesce(sum(s.cardAmount), 0) from Sale s
            where s.status = :status and s.createdAt >= :from and s.createdAt < :to
            """)
    BigDecimal sumCard(@Param("status") Sale.Status status, @Param("from") Instant from, @Param("to") Instant to);

    @Query("""
            select s.createdAt, s.total from Sale s
            where s.status = :status and s.createdAt >= :from and s.createdAt < :to
            """)
    List<Object[]> timesAndTotals(@Param("status") Sale.Status status, @Param("from") Instant from, @Param("to") Instant to);
}
