package com.freepos.v1.sale;

import com.freepos.v1.common.BusinessRuleException;
import com.freepos.v1.product.ProductRequest;
import com.freepos.v1.product.ProductResponse;
import com.freepos.v1.product.ProductService;
import com.freepos.v1.shift.CashMovement;
import com.freepos.v1.shift.ShiftReport;
import com.freepos.v1.shift.ShiftRequests;
import com.freepos.v1.shift.ShiftService;
import com.freepos.v1.stock.StockAdjustRequest;
import com.freepos.v1.stock.StockMovement;
import com.freepos.v1.stock.StockMovementResponse;
import com.freepos.v1.stock.StockService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class SaleServiceTests {

    @Autowired SaleService saleService;
    @Autowired ProductService productService;
    @Autowired StockService stockService;
    @Autowired ShiftService shiftService;

    private ProductResponse product(String name, String price, int stock) {
        return productService.create(new ProductRequest(name + " " + System.nanoTime(), null, null,
                new BigDecimal(price), stock, true));
    }

    private static SaleRequest cash(List<SaleRequest.Item> items, String discount, String tendered) {
        return new SaleRequest(items, discount == null ? null : new BigDecimal(discount),
                Sale.PaymentMethod.CASH, new BigDecimal(tendered), null, null);
    }

    private static SaleRequest card(List<SaleRequest.Item> items) {
        return new SaleRequest(items, null, Sale.PaymentMethod.CARD, null, null, null);
    }

    private static List<SaleRequest.Item> items(Object... idQty) {
        List<SaleRequest.Item> list = new java.util.ArrayList<>();
        for (int i = 0; i < idQty.length; i += 2) list.add(new SaleRequest.Item((Long) idQty[i], (Integer) idQty[i + 1]));
        return list;
    }

    @Test
    void cashSaleDecrementsStockComputesChangeAndLogsMovement() {
        ProductResponse tea = product("Tea", "150.00", 10);

        SaleResponse sale = saleService.checkout(cash(items(tea.id(), 2, tea.id(), 1), "50.00", "500.00"));

        assertEquals(new BigDecimal("450.00"), sale.subtotal());
        assertEquals(new BigDecimal("400.00"), sale.total());
        assertEquals(new BigDecimal("100.00"), sale.changeDue());
        assertEquals(new BigDecimal("400.00"), sale.cashAmount());
        assertEquals(1, sale.items().size(), "duplicate lines are merged");
        assertEquals(7, productService.get(tea.id()).stockQuantity());

        List<StockMovementResponse> history = stockService.history(tea.id(), 10);
        assertEquals(StockMovement.Type.SALE, history.get(0).type());
        assertEquals(-3, history.get(0).quantityChange());
        assertEquals(7, history.get(0).balanceAfter());
        assertEquals(StockMovement.Type.INITIAL, history.get(1).type());
    }

    @Test
    void splitPaymentRecordsCashAndCardPortions() {
        ProductResponse rice = product("Rice", "1000.00", 5);

        SaleResponse sale = saleService.checkout(new SaleRequest(items(rice.id(), 2), null,
                Sale.PaymentMethod.SPLIT, new BigDecimal("1000.00"), new BigDecimal("1200.00"), null));

        assertEquals(new BigDecimal("1200.00"), sale.cardAmount());
        assertEquals(new BigDecimal("800.00"), sale.cashAmount());
        assertEquals(new BigDecimal("200.00"), sale.changeDue());

        assertThrows(BusinessRuleException.class, () -> saleService.checkout(new SaleRequest(items(rice.id(), 1), null,
                Sale.PaymentMethod.SPLIT, new BigDecimal("0"), new BigDecimal("1000.00"), null)),
                "card portion must be less than the total");
    }

    @Test
    void rejectsOversellAndShortCashWithoutTouchingStock() {
        ProductResponse milk = product("Milk", "300.00", 1);

        assertThrows(BusinessRuleException.class, () -> saleService.checkout(card(items(milk.id(), 2))));
        assertThrows(BusinessRuleException.class, () -> saleService.checkout(cash(items(milk.id(), 1), null, "100")));
        assertEquals(1, productService.get(milk.id()).stockQuantity());
    }

    @Test
    void partialReturnsShareTheDiscountAndRestock() {
        ProductResponse soap = product("Soap", "100.00", 10);
        ProductResponse oil = product("Oil", "300.00", 10);
        // subtotal 500, discount 50 -> customer paid 90%
        SaleResponse sale = saleService.checkout(cash(items(soap.id(), 2, oil.id(), 1), "50.00", "450.00"));
        Long soapItem = sale.items().get(0).itemId();
        Long oilItem = sale.items().get(1).itemId();

        SaleResponse afterFirst = saleService.returnItems(sale.id(),
                new ReturnRequest(List.of(new ReturnRequest.Line(soapItem, 1)), null, "Damaged", null));
        assertEquals(new BigDecimal("90.00"), afterFirst.refundedTotal());
        assertEquals(1, afterFirst.items().get(0).returnedQuantity());
        assertEquals(9, productService.get(soap.id()).stockQuantity());

        assertThrows(BusinessRuleException.class, () -> saleService.returnItems(sale.id(),
                new ReturnRequest(List.of(new ReturnRequest.Line(soapItem, 2)), null, null, null)),
                "cannot return more than was bought");
        assertThrows(BusinessRuleException.class, () -> saleService.voidSale(sale.id()),
                "sales with returns cannot be voided");

        SaleResponse afterAll = saleService.returnItems(sale.id(), new ReturnRequest(
                List.of(new ReturnRequest.Line(soapItem, 1), new ReturnRequest.Line(oilItem, 1)), null, null, null));
        assertEquals(sale.total(), afterAll.refundedTotal(), "full return refunds exactly what was paid");
        assertEquals(2, afterAll.returns().size());
        assertEquals(10, productService.get(oil.id()).stockQuantity());
    }

    @Test
    void voidRestoresStockAndIsExcludedFromSummary() {
        ProductResponse bread = product("Bread", "1000.00", 4);
        SalesSummary before = saleService.summary(LocalDate.now(), ZoneId.systemDefault());

        SaleResponse sale = saleService.checkout(card(items(bread.id(), 3)));
        assertEquals(1, productService.get(bread.id()).stockQuantity());

        SaleResponse voided = saleService.voidSale(sale.id());
        assertEquals(Sale.Status.VOIDED, voided.status());
        assertEquals(4, productService.get(bread.id()).stockQuantity());
        assertThrows(BusinessRuleException.class, () -> saleService.voidSale(sale.id()));

        SalesSummary after = saleService.summary(LocalDate.now(), ZoneId.systemDefault());
        assertEquals(before.grossTotal(), after.grossTotal());
        assertEquals(before.voidedCount() + 1, after.voidedCount());
    }

    @Test
    void stockAdjustmentsRequireReasonAndCannotGoNegative() {
        ProductResponse eggs = product("Eggs", "50.00", 3);

        assertEquals(15, stockService.adjust(eggs.id(),
                new StockAdjustRequest(StockMovement.Type.RECEIVE, 12, "Supplier delivery")).stockQuantity());
        assertThrows(BusinessRuleException.class, () -> stockService.adjust(eggs.id(),
                new StockAdjustRequest(StockMovement.Type.ADJUST, -2, " ")));
        assertThrows(BusinessRuleException.class, () -> stockService.adjust(eggs.id(),
                new StockAdjustRequest(StockMovement.Type.ADJUST, -16, "Count")));
        assertEquals(13, stockService.adjust(eggs.id(),
                new StockAdjustRequest(StockMovement.Type.ADJUST, -2, "Broken")).stockQuantity());
    }

    @Test
    void shiftReportReconcilesTheCashDrawer() {
        shiftService.current().ifPresent(s -> shiftService.close(new ShiftRequests.Close(BigDecimal.ZERO, null, null)));
        ProductResponse cake = product("Cake", "500.00", 20);

        shiftService.open(new ShiftRequests.Open(new BigDecimal("2000.00"), null));
        assertThrows(BusinessRuleException.class, () -> shiftService.open(new ShiftRequests.Open(BigDecimal.ZERO, null)));

        saleService.checkout(cash(items(cake.id(), 2), null, "1000.00"));                 // +1000 cash
        saleService.checkout(card(items(cake.id(), 1)));                                   // card only
        SaleResponse split = saleService.checkout(new SaleRequest(items(cake.id(), 2), null,
                Sale.PaymentMethod.SPLIT, new BigDecimal("500.00"), new BigDecimal("600.00"), null)); // +400 cash
        saleService.returnItems(split.id(), new ReturnRequest(
                List.of(new ReturnRequest.Line(split.items().get(0).itemId(), 1)), Sale.PaymentMethod.CASH, null, null)); // -500 cash
        shiftService.addCash(new ShiftRequests.Cash(CashMovement.Type.PAY_OUT, new BigDecimal("300.00"), "Milk supplier"));
        shiftService.addCash(new ShiftRequests.Cash(CashMovement.Type.PAY_IN, new BigDecimal("100.00"), "Change top-up"));

        // 2000 + 1000 + 400 - 500 - 300 + 100 = 2700
        ShiftReport closed = shiftService.close(new ShiftRequests.Close(new BigDecimal("2650.00"), "Short", null));
        assertEquals(com.freepos.v1.shift.Shift.Status.CLOSED, closed.status());
        assertEquals(new BigDecimal("2700.00"), closed.expectedCash());
        assertEquals(new BigDecimal("-50.00"), closed.variance());
        assertEquals(new BigDecimal("1100.00"), closed.cardSales());
        assertEquals(3, closed.saleCount());
        assertTrue(shiftService.current().isEmpty());
    }

}
