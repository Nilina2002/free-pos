package com.freepos.v1.product;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name="product")
@Getter
@Setter
@NoArgsConstructor
public class Product{
    @Id
    @GeneratedValue(strategy =GenerationType.IDENTITY)
    private Long id;

    @Column(nullable=false, length=120)
    private String name;

    @Column(nullable=true, length=64)
    private String barcode;

    @Column(length=500)
    private String description;

    @Column(nullable=false, precision=12, scale=2)
    private BigDecimal price;

    @Column(nullable=false)
    private Integer stockQuantity=0;

    @Column(nullable=false)
    private boolean active=true;

    @CreationTimestamp
    @Column(nullable=false, updatable=false)
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;
}