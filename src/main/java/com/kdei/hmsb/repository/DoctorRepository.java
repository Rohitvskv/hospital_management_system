package com.kdei.hmsb.repository;

import com.kdei.hmsb.model.Doctor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;

import java.util.Optional;

public interface DoctorRepository extends JpaRepository<Doctor, Long> {
    // Serialize bookings for one doctor across application instances.
    @Override
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from Doctor d where d.id = :id")
    Optional<Doctor> findById(Long id);

    @Query("select d from Doctor d where lower(d.email) = lower(:email)")
    Optional<Doctor> findByEmail(String email);
}
