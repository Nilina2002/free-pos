package com.freepos.v1.product;

import com.freepos.v1.common.BusinessRuleException;
import com.freepos.v1.common.ResourceNotFoundException;
import com.freepos.v1.sale.SaleItemRepository;
import com.freepos.v1.stock.StockMovement;
import com.freepos.v1.stock.StockMovementRepository;
import com.freepos.v1.stock.StockService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProductService {
    private final ProductRepository productRepository;
    private final StockService stockService;
    private final StockMovementRepository stockMovementRepository;
    private final SaleItemRepository saleItemRepository;
    private final Validator validator;

    //--------------READ----------------
    public Page<ProductResponse> list(String search, boolean lowStockOnly, int lowStockThreshold, Pageable pageable){
        Page<Product> page;
        if (lowStockOnly) {
            page = productRepository.findLowStock(lowStockThreshold, pageable);
        } else if (search == null || search.isBlank()) {
            page = productRepository.findAll(pageable);
        } else {
            page = productRepository.search(search.trim(), pageable);
        }
        return page.map(ProductResponse::from);
    }

    public List<ProductResponse> lookup(String q){
        if (q == null || q.isBlank()) return List.of();
        return productRepository.lookupActive(q.trim(), PageRequest.of(0, 25)).stream()
                .map(ProductResponse::from)
                .toList();
    }

    public List<ProductResponse> all() {
        return productRepository.findAll(org.springframework.data.domain.Sort.by("name")).stream()
                .map(ProductResponse::from).toList();
    }

    public ProductResponse get(Long id){
        return ProductResponse.from(findOrThrow(id));
    }

    public ProductResponse getByBarCode(String barcode){
        Product product = productRepository.findByBarcode(barcode).orElseThrow(()-> new ResourceNotFoundException("No product with barcode "+ barcode));
        return ProductResponse.from(product);
    }

    //----------CREATE---------
    @Transactional
    public ProductResponse create(ProductRequest request) {
        String barcode = clean(request.barcode());
        if (barcode != null && productRepository.existsByBarcode(barcode)) {
            throw new BusinessRuleException("Barcode " + barcode + " is already used");
        }
        return ProductResponse.from(insert(request));
    }

    //----------UPDATE----------
    @Transactional
    public ProductResponse update(Long id, ProductRequest request){
        Product product = productRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product " + id + " not found"));
        String barcode = clean(request.barcode());
        if (barcode != null && productRepository.existsByBarcodeAndIdNot(barcode, id)) {
            throw new BusinessRuleException("Barcode " + barcode + " is already used by another product");
        }
        applyUpdate(product, request, "Edited product");
        return ProductResponse.from(product);
    }

    //-----------DELETE---------------
    @Transactional
    public void delete(Long id){
        Product product = findOrThrow(id);
        if (saleItemRepository.existsByProductId(id)) {
            throw new BusinessRuleException(product.getName()
                    + " has sales history and cannot be deleted. Untick 'Available for sale' instead.");
        }
        stockMovementRepository.deleteByProductId(id);
        productRepository.delete(product);
        productRepository.flush();
    }

    //-----------IMPORT---------------
    /** Upserts products: rows whose barcode matches an existing product update it, others are created. */
    @Transactional
    public ImportResult importProducts(List<ProductRequest> rows) {
        int created = 0, updated = 0;
        List<String> errors = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            ProductRequest row = rows.get(i);
            String label = "Row " + (i + 2); // +2: 1-based and the CSV header line
            Set<ConstraintViolation<ProductRequest>> violations = validator.validate(row);
            if (!violations.isEmpty()) {
                errors.add(label + ": " + violations.iterator().next().getMessage());
                continue;
            }
            String barcode = clean(row.barcode());
            Optional<Product> existing = barcode == null ? Optional.empty() : productRepository.findByBarcode(barcode);
            if (existing.isPresent()) {
                applyUpdate(existing.get(), row, "CSV import");
                updated++;
            } else {
                insert(row);
                created++;
            }
        }
        return new ImportResult(created, updated, errors);
    }

    //-----------HELPERS---------------
    public Product findOrThrow(Long id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product " + id + " not found"));
    }

    private Product insert(ProductRequest request) {
        Product product = new Product();
        copyFields(request, product);
        product.setStockQuantity(request.stockQuantity());
        Product saved = productRepository.save(product);
        stockService.record(saved, StockMovement.Type.INITIAL, saved.getStockQuantity(), "Opening stock", null);
        return saved;
    }

    private void applyUpdate(Product product, ProductRequest request, String stockReason) {
        int oldQty = product.getStockQuantity();
        copyFields(request, product);
        product.setStockQuantity(request.stockQuantity());
        stockService.record(product, StockMovement.Type.ADJUST, request.stockQuantity() - oldQty, stockReason, null);
    }

    private void copyFields(ProductRequest r, Product p) {
        p.setName(r.name().trim());
        p.setBarcode(clean(r.barcode()));
        p.setDescription(r.description());
        p.setPrice(r.price());
        if (r.active() != null) {
            p.setActive(r.active());
        }
    }

    private static String clean(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }
}
