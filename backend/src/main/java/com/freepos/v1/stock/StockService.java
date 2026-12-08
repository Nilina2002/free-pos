package com.freepos.v1.stock;

import com.freepos.v1.common.BusinessRuleException;
import com.freepos.v1.common.ResourceNotFoundException;
import com.freepos.v1.product.Product;
import com.freepos.v1.product.ProductRepository;
import com.freepos.v1.product.ProductResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StockService {

    private final StockMovementRepository movementRepository;
    private final ProductRepository productRepository;

    /** Applies a stock change to a (locked or freshly loaded) product and logs it. */
    @Transactional
    public void change(Product product, StockMovement.Type type, int delta, String reason, String reference) {
        int newQty = product.getStockQuantity() + delta;
        if (newQty < 0) {
            throw new BusinessRuleException("Stock for " + product.getName() + " cannot go below zero (current: "
                    + product.getStockQuantity() + ")");
        }
        product.setStockQuantity(newQty);
        record(product, type, delta, reason, reference);
    }

    /** Logs a change that has already been applied to the product. */
    @Transactional
    public void record(Product product, StockMovement.Type type, int delta, String reason, String reference) {
        if (delta == 0) return;
        StockMovement m = new StockMovement();
        m.setProduct(product);
        m.setType(type);
        m.setQuantityChange(delta);
        m.setBalanceAfter(product.getStockQuantity());
        m.setReason(blankToNull(reason));
        m.setReference(reference);
        movementRepository.save(m);
    }

    @Transactional
    public ProductResponse adjust(Long productId, StockAdjustRequest request) {
        Product product = productRepository.findByIdForUpdate(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product " + productId + " not found"));
        int qty = request.quantity();
        switch (request.type()) {
            case RECEIVE -> {
                if (qty <= 0) throw new BusinessRuleException("Received quantity must be at least 1");
            }
            case ADJUST -> {
                if (qty == 0) throw new BusinessRuleException("Adjustment cannot be zero");
                if (request.reason() == null || request.reason().isBlank()) {
                    throw new BusinessRuleException("Give a reason for the adjustment (e.g. damaged, stock count)");
                }
            }
            default -> throw new BusinessRuleException("Only RECEIVE or ADJUST can be entered manually");
        }
        change(product, request.type(), qty, request.reason(), null);
        return ProductResponse.from(product);
    }

    public List<StockMovementResponse> history(Long productId, int limit) {
        if (!productRepository.existsById(productId)) {
            throw new ResourceNotFoundException("Product " + productId + " not found");
        }
        return movementRepository.findByProductIdOrderByIdDesc(productId, PageRequest.of(0, limit)).stream()
                .map(StockMovementResponse::from).toList();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
