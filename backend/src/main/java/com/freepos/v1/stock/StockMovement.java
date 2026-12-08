package com.freepos.v1.stock;

import com.freepos.v1.product.Product;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

/** Append-only audit trail of every change to a product's stock level. */
@Entity
@Table(name = "stock_movement", indexes = @Index(name = "idx_stock_movement_product", columnList = "product_id, createdAt"))
@Getter
@Setter
@NoArgsConstructor
public class StockMovement {

    public enum Type { INITIAL, SALE, VOID, RETURN, RECEIVE, ADJUST }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Type type;

    /** Signed change: negative for stock leaving, positive for stock arriving. */
    @Column(nullable = false)
    private Integer quantityChange;

    @Column(nullable = false)
    private Integer balanceAfter;

    @Column(length = 200)
    private String reason;

    /** e.g. "Sale #12" */
    @Column(length = 60)
    private String reference;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
}
