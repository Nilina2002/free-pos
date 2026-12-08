package com.freepos.v1.sale;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface SaleItemRepository extends JpaRepository<SaleItem, Long> {

    boolean existsByProductId(Long productId);

    /** Rows of [productId, productName, unitsSold (net of returns), revenue (net of returns, before sale discount)]. */
    @Query("""
            select i.product.id, max(i.productName),
                   sum(i.quantity - i.returnedQuantity),
                   sum(i.unitPrice * (i.quantity - i.returnedQuantity))
            from SaleItem i
            where i.sale.status = :status and i.sale.createdAt >= :from and i.sale.createdAt < :to
            group by i.product.id
            having sum(i.quantity - i.returnedQuantity) > 0
            order by sum(i.quantity - i.returnedQuantity) desc
            """)
    List<Object[]> topProducts(@Param("status") Sale.Status status,
                               @Param("from") Instant from,
                               @Param("to") Instant to,
                               Pageable pageable);
}
