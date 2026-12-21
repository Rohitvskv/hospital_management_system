package com.kdei.hmsb.repository;

import com.kdei.hmsb.model.MedicineStock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;

import java.util.Optional;
import java.util.List;

public interface MedicineStockRepository extends JpaRepository<MedicineStock, Long> {
    @Override
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from MedicineStock m where m.id = :id")
    Optional<MedicineStock> findById(Long id);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<MedicineStock> findByMedicineNameIgnoreCase(String name);
    List<MedicineStock> findByQuantityGreaterThan(int quantity, Pageable pageable);
}
