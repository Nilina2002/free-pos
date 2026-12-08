package com.freepos.v1.shift;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/shifts")
@RequiredArgsConstructor
public class ShiftController {

    private final ShiftService shiftService;

    /** The open shift with live figures, or 204 if no shift is open. */
    @GetMapping("/current")
    public ResponseEntity<ShiftReport> current() {
        return shiftService.current().map(ResponseEntity::ok).orElse(ResponseEntity.noContent().build());
    }

    @GetMapping
    public List<ShiftReport> recent(@RequestParam(defaultValue = "20") int limit) {
        return shiftService.recent(Math.min(Math.max(limit, 1), 100));
    }

    @GetMapping("/{id}")
    public ShiftReport get(@PathVariable Long id) {
        return shiftService.get(id);
    }

    @PostMapping("/open")
    @ResponseStatus(HttpStatus.CREATED)
    public ShiftReport open(@Valid @RequestBody ShiftRequests.Open request) {
        return shiftService.open(request);
    }

    @PostMapping("/current/cash")
    public ShiftReport cash(@Valid @RequestBody ShiftRequests.Cash request) {
        return shiftService.addCash(request);
    }

    @PostMapping("/current/close")
    public ShiftReport close(@Valid @RequestBody ShiftRequests.Close request) {
        return shiftService.close(request);
    }
}
