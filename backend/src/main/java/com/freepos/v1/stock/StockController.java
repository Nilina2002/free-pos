package com.freepos.v1.stock;

import com.freepos.v1.product.ProductResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/products/{id}/stock")
@RequiredArgsConstructor
public class StockController {

    private final StockService stockService;

    @PostMapping
    public ProductResponse adjust(@PathVariable Long id, @Valid @RequestBody StockAdjustRequest request) {
        return stockService.adjust(id, request);
    }

    @GetMapping
    public List<StockMovementResponse> history(@PathVariable Long id, @RequestParam(defaultValue = "100") int limit) {
        return stockService.history(id, Math.min(Math.max(limit, 1), 500));
    }
}
