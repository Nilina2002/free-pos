package com.freepos.v1.report;

import com.freepos.v1.product.ProductResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;

    @GetMapping("/hourly")
    public List<ReportService.HourBucket> hourly(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        ZoneId zone = ZoneId.systemDefault();
        return reportService.hourly(date != null ? date : LocalDate.now(zone), zone);
    }

    /** Best sellers for one day, or for the last N days when `days` is given. */
    @GetMapping("/top-products")
    public List<ReportService.TopProduct> topProducts(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) Integer days,
            @RequestParam(defaultValue = "10") int limit) {
        ZoneId zone = ZoneId.systemDefault();
        LocalDate end = date != null ? date : LocalDate.now(zone);
        LocalDate start = days != null ? end.minusDays(Math.max(days, 1) - 1L) : end;
        return reportService.topProducts(start.atStartOfDay(zone).toInstant(),
                end.plusDays(1).atStartOfDay(zone).toInstant(), Math.min(Math.max(limit, 1), 100));
    }

    @GetMapping("/quick-pick")
    public List<ProductResponse> quickPick(@RequestParam(defaultValue = "12") int limit) {
        return reportService.quickPick(Math.min(Math.max(limit, 1), 40));
    }
}
