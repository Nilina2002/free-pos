package com.freepos.v1.product;

import com.freepos.v1.common.BusinessRuleException;
import com.freepos.v1.sale.Sale;
import com.freepos.v1.sale.SaleRequest;
import com.freepos.v1.sale.SaleService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class ProductServiceTests {

    @Autowired ProductService productService;
    @Autowired SaleService saleService;

    @Test
    void importUpsertsByBarcodeAndReportsBadRows() {
        String code = "IMP" + System.nanoTime();
        productService.create(new ProductRequest("Old name", code, null, new BigDecimal("10"), 1, true));

        ImportResult result = productService.importProducts(List.of(
                new ProductRequest("New name", code, null, new BigDecimal("12.50"), 8, true),
                new ProductRequest("Fresh item", code + "X", null, new BigDecimal("5"), 3, true),
                new ProductRequest("", null, null, new BigDecimal("5"), 3, true)));

        assertEquals(1, result.created());
        assertEquals(1, result.updated());
        assertEquals(1, result.errors().size());
        assertTrue(result.errors().get(0).startsWith("Row 4"));
        ProductResponse updated = productService.getByBarCode(code);
        assertEquals("New name", updated.name());
        assertEquals(8, updated.stockQuantity());
    }

    @Test
    void deleteIsRefusedOnceAProductHasBeenSold() {
        ProductResponse unsold = productService.create(new ProductRequest("Unsold " + System.nanoTime(), null, null, BigDecimal.ONE, 5, true));
        productService.delete(unsold.id()); // has an INITIAL stock movement, still deletable

        ProductResponse sold = productService.create(new ProductRequest("Sold " + System.nanoTime(), null, null, BigDecimal.ONE, 5, true));
        saleService.checkout(new SaleRequest(List.of(new SaleRequest.Item(sold.id(), 1)), null,
                Sale.PaymentMethod.CARD, null, null, null));
        assertThrows(BusinessRuleException.class, () -> productService.delete(sold.id()));
    }
}
