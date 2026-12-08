package com.freepos.v1.report;

import com.freepos.v1.product.Product;
import com.freepos.v1.product.ProductRepository;
import com.freepos.v1.product.ProductResponse;
import com.freepos.v1.sale.Sale;
import com.freepos.v1.sale.SaleItemRepository;
import com.freepos.v1.sale.SaleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReportService {

    public record HourBucket(int hour, long saleCount, BigDecimal total) {}
    public record TopProduct(Long productId, String name, long quantity, BigDecimal revenue) {}

    private final SaleRepository saleRepository;
    private final SaleItemRepository saleItemRepository;
    private final ProductRepository productRepository;

    public List<HourBucket> hourly(LocalDate date, ZoneId zone) {
        Instant from = date.atStartOfDay(zone).toInstant();
        Instant to = date.plusDays(1).atStartOfDay(zone).toInstant();
        long[] counts = new long[24];
        BigDecimal[] totals = new BigDecimal[24];
        Arrays.fill(totals, BigDecimal.ZERO);
        for (Object[] row : saleRepository.timesAndTotals(Sale.Status.COMPLETED, from, to)) {
            int hour = ((Instant) row[0]).atZone(zone).getHour();
            counts[hour]++;
            totals[hour] = totals[hour].add((BigDecimal) row[1]);
        }
        List<HourBucket> result = new ArrayList<>(24);
        for (int h = 0; h < 24; h++) result.add(new HourBucket(h, counts[h], totals[h]));
        return result;
    }

    public List<TopProduct> topProducts(Instant from, Instant to, int limit) {
        return saleItemRepository.topProducts(Sale.Status.COMPLETED, from, to, PageRequest.of(0, limit)).stream()
                .map(r -> new TopProduct((Long) r[0], (String) r[1], ((Number) r[2]).longValue(), (BigDecimal) r[3]))
                .toList();
    }

    /**
     * Products for the register's one-tap grid: best sellers over the last 30 days,
     * topped up alphabetically with other active products when there is little history.
     */
    public List<ProductResponse> quickPick(int limit) {
        Instant to = Instant.now();
        Instant from = to.minusSeconds(30L * 24 * 3600);
        List<Long> ids = topProducts(from, to, limit * 2).stream().map(TopProduct::productId).toList();
        Map<Long, Product> byId = new HashMap<>();
        productRepository.findAllById(ids).forEach(p -> byId.put(p.getId(), p));

        LinkedHashMap<Long, Product> picked = new LinkedHashMap<>();
        for (Long id : ids) {
            Product p = byId.get(id);
            if (p != null && p.isActive() && picked.size() < limit) picked.put(id, p);
        }
        if (picked.size() < limit) {
            for (Product p : productRepository.findAll(Sort.by("name"))) {
                if (picked.size() >= limit) break;
                if (p.isActive()) picked.putIfAbsent(p.getId(), p);
            }
        }
        return picked.values().stream().map(ProductResponse::from).toList();
    }
}
