package com.freepos.v1.sale;

import com.freepos.v1.common.BusinessRuleException;
import com.freepos.v1.common.ResourceNotFoundException;
import com.freepos.v1.model.Users;
import com.freepos.v1.product.Product;
import com.freepos.v1.product.ProductRepository;
import com.freepos.v1.stock.StockMovement;
import com.freepos.v1.stock.StockService;
import com.freepos.v1.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SaleService {

    private final SaleRepository saleRepository;
    private final SaleReturnRepository returnRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final StockService stockService;

    //----------CHECKOUT----------
    @Transactional
    public SaleResponse checkout(SaleRequest request) {
        // Merge duplicate lines for the same product so stock is checked against the combined quantity.
        Map<Long, Integer> quantities = new LinkedHashMap<>();
        for (SaleRequest.Item item : request.items()) {
            quantities.merge(item.productId(), item.quantity(), Integer::sum);
        }

        Sale sale = new Sale();
        BigDecimal subtotal = BigDecimal.ZERO;

        for (Map.Entry<Long, Integer> entry : quantities.entrySet()) {
            Product product = productRepository.findByIdForUpdate(entry.getKey())
                    .orElseThrow(() -> new ResourceNotFoundException("Product " + entry.getKey() + " not found"));
            int qty = entry.getValue();

            if (!product.isActive()) {
                throw new BusinessRuleException(product.getName() + " is not available for sale");
            }
            if (product.getStockQuantity() < qty) {
                throw new BusinessRuleException("Not enough stock for " + product.getName()
                        + " (available: " + product.getStockQuantity() + ", requested: " + qty + ")");
            }

            BigDecimal lineTotal = money(product.getPrice().multiply(BigDecimal.valueOf(qty)));
            SaleItem line = new SaleItem();
            line.setProduct(product);
            line.setProductName(product.getName());
            line.setUnitPrice(product.getPrice());
            line.setQuantity(qty);
            line.setLineTotal(lineTotal);
            sale.addItem(line);
            subtotal = subtotal.add(lineTotal);
        }

        BigDecimal discount = money(request.discount());
        if (discount.compareTo(subtotal) > 0) {
            throw new BusinessRuleException("Discount cannot exceed the subtotal");
        }
        BigDecimal total = money(subtotal.subtract(discount));

        BigDecimal tendered = money(request.amountTendered());
        BigDecimal card;
        BigDecimal cashDue;
        switch (request.paymentMethod()) {
            case CASH -> {
                card = BigDecimal.ZERO.setScale(2);
                cashDue = total;
            }
            case CARD -> {
                card = total;
                cashDue = BigDecimal.ZERO.setScale(2);
                tendered = BigDecimal.ZERO.setScale(2);
            }
            case SPLIT -> {
                card = money(request.cardAmount());
                if (card.signum() <= 0 || card.compareTo(total) >= 0) {
                    throw new BusinessRuleException("For a split payment the card amount must be more than 0 and less than the total");
                }
                cashDue = total.subtract(card);
            }
            default -> throw new IllegalStateException();
        }
        if (tendered.compareTo(cashDue) < 0) {
            throw new BusinessRuleException("Cash received (" + tendered + ") is less than the cash due (" + cashDue + ")");
        }

        sale.setCashier(findCashier(request.cashierId()));
        sale.setSubtotal(money(subtotal));
        sale.setDiscount(discount);
        sale.setTotal(total);
        sale.setPaymentMethod(request.paymentMethod());
        sale.setAmountTendered(tendered);
        sale.setCardAmount(card);
        sale.setCashAmount(cashDue);
        sale.setChangeDue(money(tendered.subtract(cashDue)));

        Sale saved = saleRepository.save(sale);
        String ref = "Sale #" + saved.getId();
        for (SaleItem item : saved.getItems()) {
            stockService.change(item.getProduct(), StockMovement.Type.SALE, -item.getQuantity(), null, ref);
        }
        return SaleResponse.detailed(saved);
    }

    //----------RETURNS----------
    @Transactional
    public SaleResponse returnItems(Long saleId, ReturnRequest request) {
        Sale sale = saleRepository.findDetailedById(saleId)
                .orElseThrow(() -> new ResourceNotFoundException("Sale " + saleId + " not found"));
        if (sale.getStatus() != Sale.Status.COMPLETED) {
            throw new BusinessRuleException("Only completed sales can have returns");
        }

        Sale.PaymentMethod method = request.refundMethod() != null ? request.refundMethod()
                : (sale.getPaymentMethod() == Sale.PaymentMethod.CARD ? Sale.PaymentMethod.CARD : Sale.PaymentMethod.CASH);
        if (method == Sale.PaymentMethod.SPLIT) {
            throw new BusinessRuleException("Refund method must be CASH or CARD");
        }
        if (method == Sale.PaymentMethod.CARD && sale.getCardAmount().signum() == 0) {
            throw new BusinessRuleException("This sale was paid in cash — refund in cash");
        }

        Map<Long, Integer> quantities = new LinkedHashMap<>();
        for (ReturnRequest.Line line : request.lines()) {
            quantities.merge(line.itemId(), line.quantity(), Integer::sum);
        }

        SaleReturn saleReturn = new SaleReturn();
        saleReturn.setSale(sale);
        saleReturn.setRefundMethod(method);
        saleReturn.setReason(request.reason() == null || request.reason().isBlank() ? null : request.reason().trim());
        saleReturn.setCashier(findCashier(request.cashierId()));

        // Refunds are proportional to what the customer actually paid, so an order-level discount is shared out.
        BigDecimal ratio = sale.getSubtotal().signum() == 0 ? BigDecimal.ZERO
                : sale.getTotal().divide(sale.getSubtotal(), 10, RoundingMode.HALF_UP);
        BigDecimal refund = BigDecimal.ZERO;

        for (Map.Entry<Long, Integer> entry : quantities.entrySet()) {
            SaleItem item = sale.getItems().stream()
                    .filter(i -> i.getId().equals(entry.getKey()))
                    .findFirst()
                    .orElseThrow(() -> new BusinessRuleException("Item " + entry.getKey() + " is not part of sale " + saleId));
            int qty = entry.getValue();
            if (qty > item.returnableQuantity()) {
                throw new BusinessRuleException("Only " + item.returnableQuantity() + " of " + item.getProductName()
                        + " can still be returned");
            }
            BigDecimal amount = money(item.getUnitPrice().multiply(BigDecimal.valueOf(qty)).multiply(ratio));
            item.setReturnedQuantity(item.getReturnedQuantity() + qty);

            SaleReturnLine line = new SaleReturnLine();
            line.setSaleItem(item);
            line.setQuantity(qty);
            line.setAmount(amount);
            saleReturn.addLine(line);
            refund = refund.add(amount);
        }

        BigDecimal remaining = sale.getTotal().subtract(sale.getRefundedTotal());
        boolean everythingReturned = sale.getItems().stream().allMatch(i -> i.returnableQuantity() == 0);
        if (everythingReturned || refund.compareTo(remaining) > 0) {
            refund = remaining; // absorb rounding so refunds never exceed (or fall short of) what was paid
        }
        saleReturn.setAmount(money(refund));
        sale.setRefundedTotal(money(sale.getRefundedTotal().add(refund)));
        sale.getReturns().add(saleReturn);
        returnRepository.save(saleReturn);

        String ref = "Return on sale #" + saleId;
        for (SaleReturnLine line : saleReturn.getLines()) {
            Product product = productRepository.findByIdForUpdate(line.getSaleItem().getProduct().getId()).orElseThrow();
            stockService.change(product, StockMovement.Type.RETURN, line.getQuantity(), saleReturn.getReason(), ref);
        }
        return SaleResponse.detailed(sale);
    }

    //----------VOID----------
    @Transactional
    public SaleResponse voidSale(Long id) {
        Sale sale = saleRepository.findDetailedById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Sale " + id + " not found"));
        if (sale.getStatus() == Sale.Status.VOIDED) {
            throw new BusinessRuleException("Sale " + id + " is already voided");
        }
        if (sale.getRefundedTotal().signum() > 0) {
            throw new BusinessRuleException("Sale " + id + " has returns and cannot be voided. Return the remaining items instead.");
        }
        String ref = "Void of sale #" + id;
        for (SaleItem item : sale.getItems()) {
            Product product = productRepository.findByIdForUpdate(item.getProduct().getId()).orElseThrow();
            stockService.change(product, StockMovement.Type.VOID, item.getQuantity(), null, ref);
        }
        sale.setStatus(Sale.Status.VOIDED);
        sale.setVoidedAt(Instant.now());
        return SaleResponse.detailed(sale);
    }

    //----------READ----------
    public SaleResponse get(Long id) {
        return saleRepository.findDetailedById(id)
                .map(SaleResponse::detailed)
                .orElseThrow(() -> new ResourceNotFoundException("Sale " + id + " not found"));
    }

    public Page<SaleResponse> listForDay(LocalDate date, ZoneId zone, int page, int size) {
        Instant from = date.atStartOfDay(zone).toInstant();
        Instant to = date.plusDays(1).atStartOfDay(zone).toInstant();
        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return saleRepository.findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(from, to, pageable)
                .map(SaleResponse::summary);
    }

    public SaleTotals totalsBetween(Instant from, Instant to) {
        Sale.Status done = Sale.Status.COMPLETED;
        return new SaleTotals(
                saleRepository.countByStatusAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(done, from, to),
                saleRepository.countByStatusAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(Sale.Status.VOIDED, from, to),
                returnRepository.countByCreatedAtGreaterThanEqualAndCreatedAtLessThan(from, to),
                money(saleRepository.sumTotal(done, from, to)),
                money(saleRepository.sumCash(done, from, to)),
                money(saleRepository.sumCard(done, from, to)),
                money(returnRepository.sumByMethod(Sale.PaymentMethod.CASH, from, to)),
                money(returnRepository.sumByMethod(Sale.PaymentMethod.CARD, from, to)));
    }

    public SalesSummary summary(LocalDate date, ZoneId zone) {
        SaleTotals t = totalsBetween(date.atStartOfDay(zone).toInstant(), date.plusDays(1).atStartOfDay(zone).toInstant());
        BigDecimal average = t.saleCount() == 0 ? money(null)
                : t.gross().divide(BigDecimal.valueOf(t.saleCount()), 2, RoundingMode.HALF_UP);
        return new SalesSummary(date, t.saleCount(), t.gross(), money(t.refunds()), money(t.net()),
                money(t.cashSales().subtract(t.cashRefunds())), money(t.cardSales().subtract(t.cardRefunds())),
                average, t.returnCount(), t.voidedCount());
    }

    private Users findCashier(Long cashierId) {
        if (cashierId == null) return null;
        return userRepository.findById(cashierId)
                .orElseThrow(() -> new ResourceNotFoundException("User " + cashierId + " not found"));
    }

    static BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }
}
