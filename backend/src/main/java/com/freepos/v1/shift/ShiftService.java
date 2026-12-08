package com.freepos.v1.shift;

import com.freepos.v1.common.BusinessRuleException;
import com.freepos.v1.common.ResourceNotFoundException;
import com.freepos.v1.model.Users;
import com.freepos.v1.sale.SaleService;
import com.freepos.v1.sale.SaleTotals;
import com.freepos.v1.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ShiftService {

    private final ShiftRepository shiftRepository;
    private final UserRepository userRepository;
    private final SaleService saleService;

    public Optional<ShiftReport> current() {
        return shiftRepository.findFirstByStatusOrderByIdDesc(Shift.Status.OPEN).map(this::report);
    }

    public ShiftReport get(Long id) {
        return report(findOrThrow(id));
    }

    public List<ShiftReport> recent(int limit) {
        return shiftRepository.findAllByOrderByIdDesc(PageRequest.of(0, limit)).stream().map(this::report).toList();
    }

    @Transactional
    public ShiftReport open(ShiftRequests.Open request) {
        if (shiftRepository.findFirstByStatusOrderByIdDesc(Shift.Status.OPEN).isPresent()) {
            throw new BusinessRuleException("A shift is already open. Close it before opening a new one.");
        }
        Shift shift = new Shift();
        shift.setOpenedAt(Instant.now());
        shift.setOpeningFloat(money(request.openingFloat()));
        shift.setOpenedBy(findUser(request.cashierId()));
        return report(shiftRepository.save(shift));
    }

    @Transactional
    public ShiftReport addCash(ShiftRequests.Cash request) {
        Shift shift = openShiftOrThrow();
        CashMovement m = new CashMovement();
        m.setShift(shift);
        m.setType(request.type());
        m.setAmount(money(request.amount()));
        m.setReason(request.reason().trim());
        shift.getCashMovements().add(m);
        shiftRepository.flush();
        return report(shift);
    }

    @Transactional
    public ShiftReport close(ShiftRequests.Close request) {
        Shift shift = openShiftOrThrow();
        Instant now = Instant.now();
        ShiftReport live = report(shift, now);
        shift.setStatus(Shift.Status.CLOSED);
        shift.setClosedAt(now);
        shift.setExpectedCash(live.expectedCash());
        shift.setCountedCash(money(request.countedCash()));
        shift.setClosingNote(request.note() == null || request.note().isBlank() ? null : request.note().trim());
        shift.setClosedBy(findUser(request.cashierId()));
        return report(shift);
    }

    private ShiftReport report(Shift shift) {
        return report(shift, shift.getClosedAt() != null ? shift.getClosedAt() : Instant.now());
    }

    private ShiftReport report(Shift shift, Instant until) {
        // +1ms so sales recorded in the same instant as the close are included.
        SaleTotals t = saleService.totalsBetween(shift.getOpenedAt(), until.plusMillis(1));
        BigDecimal payIns = sum(shift, CashMovement.Type.PAY_IN);
        BigDecimal payOuts = sum(shift, CashMovement.Type.PAY_OUT);
        BigDecimal expected = shift.getExpectedCash() != null ? shift.getExpectedCash()
                : money(shift.getOpeningFloat().add(t.cashSales()).subtract(t.cashRefunds()).add(payIns).subtract(payOuts));
        BigDecimal variance = shift.getCountedCash() == null ? null : money(shift.getCountedCash().subtract(expected));

        return new ShiftReport(
                shift.getId(), shift.getStatus(),
                shift.getOpenedBy() == null ? null : shift.getOpenedBy().getName(),
                shift.getClosedBy() == null ? null : shift.getClosedBy().getName(),
                shift.getOpenedAt(), shift.getClosedAt(),
                t.saleCount(), t.returnCount(), t.voidedCount(),
                t.gross(), money(t.refunds()), money(t.net()),
                t.cardSales(), t.cardRefunds(),
                shift.getOpeningFloat(), t.cashSales(), t.cashRefunds(), payIns, payOuts,
                expected, shift.getCountedCash(), variance, shift.getClosingNote(),
                shift.getCashMovements().stream()
                        .map(m -> new ShiftReport.Movement(m.getId(), m.getType(), m.getAmount(), m.getReason(), m.getCreatedAt()))
                        .toList());
    }

    private static BigDecimal sum(Shift shift, CashMovement.Type type) {
        return money(shift.getCashMovements().stream()
                .filter(m -> m.getType() == type)
                .map(CashMovement::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    private Shift openShiftOrThrow() {
        return shiftRepository.findFirstByStatusOrderByIdDesc(Shift.Status.OPEN)
                .orElseThrow(() -> new BusinessRuleException("No shift is open"));
    }

    private Shift findOrThrow(Long id) {
        return shiftRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Shift " + id + " not found"));
    }

    private Users findUser(Long id) {
        if (id == null) return null;
        return userRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("User " + id + " not found"));
    }

    private static BigDecimal money(BigDecimal v) {
        return (v == null ? BigDecimal.ZERO : v).setScale(2, RoundingMode.HALF_UP);
    }
}
