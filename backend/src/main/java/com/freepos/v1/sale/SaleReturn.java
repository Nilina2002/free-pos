package com.freepos.v1.sale;

import com.freepos.v1.model.Users;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** A (possibly partial) return of items from a completed sale. */
@Entity
@Table(name = "sale_return", indexes = @Index(name = "idx_sale_return_created_at", columnList = "createdAt"))
@Getter
@Setter
@NoArgsConstructor
public class SaleReturn {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sale_id", nullable = false)
    private Sale sale;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cashier_id")
    private Users cashier;

    @OneToMany(mappedBy = "saleReturn", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<SaleReturnLine> lines = new ArrayList<>();

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    /** How the money went back: CASH or CARD. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Sale.PaymentMethod refundMethod;

    @Column(length = 200)
    private String reason;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    public void addLine(SaleReturnLine line) {
        line.setSaleReturn(this);
        lines.add(line);
    }
}
