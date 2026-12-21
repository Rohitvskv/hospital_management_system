package com.kdei.hmsb.repository;

import com.kdei.hmsb.model.Prescription;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;

public interface PrescriptionRepository extends JpaRepository<Prescription, Long> {
    @Query("select p.appointment.id from Prescription p where p.id = :id")
    Optional<Long> findAppointmentIdById(Long id);

    @Override
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Prescription p where p.id = :id")
    Optional<Prescription> findById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Prescription p where p.appointment.id = :appointmentId")
    Optional<Prescription> findByAppointmentId(Long appointmentId);

    List<Prescription> findByAppointmentPatientId(Long patientId);
    List<Prescription> findByDispensedFalse();
    List<Prescription> findByAppointmentPatientId(Long patientId, Pageable pageable);
    List<Prescription> findByDispensedFalse(Pageable pageable);
}
