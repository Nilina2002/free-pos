package com.freepos.v1.product;

import com.freepos.v1.common.PageResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class ProductController {

    private final ProductService productService;

    @GetMapping
    public PageResponse<ProductResponse> list(@RequestParam(required = false) String search,
                                              @RequestParam(defaultValue = "false") boolean lowStock,
                                              @RequestParam(defaultValue = "5") int threshold,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "50") int size) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 200),
                lowStock ? Sort.by("stockQuantity", "name") : Sort.by("name"));
        return PageResponse.from(productService.list(search, lowStock, threshold, pageable));
    }

    /** Every product, unpaged - used for CSV export. */
    @GetMapping("/all")
    public List<ProductResponse> all() {
        return productService.all();
    }

    /** Bulk upsert from CSV (parsed client-side); matches existing products by barcode. */
    @PostMapping("/import")
    public ImportResult importProducts(@RequestBody List<ProductRequest> rows) {
        if (rows.size() > 5000) {
            throw new com.freepos.v1.common.BusinessRuleException("Import at most 5000 rows at a time");
        }
        return productService.importProducts(rows);
    }

    /** Quick lookup for the register: active products matching name or exact barcode. */
    @GetMapping("/lookup")
    public List<ProductResponse> lookup(@RequestParam String q) {
        return productService.lookup(q);
    }

    @GetMapping("/{id}")
    public ProductResponse get(@PathVariable Long id) {
        return productService.get(id);
    }

    @GetMapping("/barcode/{barcode}")
    public ProductResponse getByBarcode(@PathVariable String barcode) {
        return productService.getByBarCode(barcode);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProductResponse create(@Valid @RequestBody ProductRequest request) {
        return productService.create(request);
    }

    @PutMapping("/{id}")
    public ProductResponse update(@PathVariable Long id, @Valid @RequestBody ProductRequest request) {
        return productService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        productService.delete(id);
    }
}
