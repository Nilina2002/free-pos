package com.freepos.v1.sale;

import com.freepos.v1.common.PageResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.ZoneId;

@RestController
@RequestMapping("/api/sales")
@RequiredArgsConstructor
public class SaleController {

    private final SaleService saleService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SaleResponse checkout(@Valid @RequestBody SaleRequest request) {
        return saleService.checkout(request);
    }

    /** Sales for one calendar day (defaults to today in the server's time zone). */
    @GetMapping
    public PageResponse<SaleResponse> list(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "100") int size) {
        ZoneId zone = ZoneId.systemDefault();
        LocalDate day = date != null ? date : LocalDate.now(zone);
        return PageResponse.from(saleService.listForDay(day, zone, Math.max(page, 0), Math.min(Math.max(size, 1), 500)));
    }

    @GetMapping("/summary")
    public SalesSummary summary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        ZoneId zone = ZoneId.systemDefault();
        return saleService.summary(date != null ? date : LocalDate.now(zone), zone);
    }

    @GetMapping("/{id}")
    public SaleResponse get(@PathVariable Long id) {
        return saleService.get(id);
    }

    @PostMapping("/{id}/returns")
    public SaleResponse returnItems(@PathVariable Long id, @Valid @RequestBody ReturnRequest request) {
        return saleService.returnItems(id, request);
    }

    @PostMapping("/{id}/void")
    public SaleResponse voidSale(@PathVariable Long id) {
        return saleService.voidSale(id);
    }
}
