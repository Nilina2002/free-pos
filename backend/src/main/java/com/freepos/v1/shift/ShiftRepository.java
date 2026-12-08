package com.freepos.v1.shift;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ShiftRepository extends JpaRepository<Shift, Long> {
    Optional<Shift> findFirstByStatusOrderByIdDesc(Shift.Status status);
    List<Shift> findAllByOrderByIdDesc(Pageable pageable);
}
