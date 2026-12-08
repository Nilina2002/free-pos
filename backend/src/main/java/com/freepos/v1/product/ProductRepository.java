package com.freepos.v1.product;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long>{
    Optional<Product> findByBarcode(String barcode);
    boolean existsByBarcode(String barcode);
    boolean existsByBarcodeAndIdNot(String barcode, Long id);
    Page<Product> findByNameContainingIgnoreCase(String name, Pageable pageable);

    @Query("select p from Product p where lower(p.name) like lower(concat('%', :q, '%')) or p.barcode = :q")
    Page<Product> search(@Param("q") String q, Pageable pageable);

    @Query("select p from Product p where p.active = true and p.stockQuantity <= :threshold")
    Page<Product> findLowStock(@Param("threshold") int threshold, Pageable pageable);

    @Query("""
            select p from Product p
            where p.active = true
              and (lower(p.name) like lower(concat('%', :q, '%')) or p.barcode = :q)
            order by p.name
            """)
    List<Product> lookupActive(@Param("q") String q, Pageable pageable);

    /** Row lock used during checkout/void so concurrent sales cannot oversell stock. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Product p where p.id = :id")
    Optional<Product> findByIdForUpdate(@Param("id") Long id);
}
