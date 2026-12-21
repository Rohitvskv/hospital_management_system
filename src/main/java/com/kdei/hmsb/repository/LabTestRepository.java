package com.kdei.hmsb.repository;

import com.kdei.hmsb.model.LabTest;
import com.kdei.hmsb.model.LabTestStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;
import java.util.Optional;

import java.util.List;

public interface LabTestRepository extends JpaRepository<LabTest, Long> {
    @Override
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from LabTest t where t.id = :id")
    Optional<LabTest> findById(Long id);
    List<LabTest> findByStatus(LabTestStatus status);
    List<LabTest> findByAppointmentPatientId(Long patientId);
    List<LabTest> findByStatus(LabTestStatus status, Pageable pageable);
    List<LabTest> findByAppointmentPatientId(Long patientId, Pageable pageable);
}
