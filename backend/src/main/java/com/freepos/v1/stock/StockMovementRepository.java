package com.freepos.v1.stock;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StockMovementRepository extends JpaRepository<StockMovement, Long> {
    List<StockMovement> findByProductIdOrderByIdDesc(Long productId, Pageable pageable);
    void deleteByProductId(Long productId);
}
