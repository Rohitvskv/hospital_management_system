package com.kdei.hmsb;

import com.kdei.hmsb.dto.*;
import com.kdei.hmsb.model.*;
import com.kdei.hmsb.repository.*;
import com.kdei.hmsb.service.HospitalServiceImpl;
import com.kdei.hmsb.service.AuditService;
import java.time.Clock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class HospitalServiceRegressionTest {
    private AppointmentRepository appointments;
    private DoctorRepository doctors;
    private UserRepository users;
    private PrescriptionRepository prescriptions;
    private MedicineStockRepository stocks;
    private ScheduleRepository schedules;
    private HospitalServiceImpl service;

    @BeforeEach
    void setUp() {
        appointments = mock(AppointmentRepository.class);
        doctors = mock(DoctorRepository.class);
        users = mock(UserRepository.class);
        prescriptions = mock(PrescriptionRepository.class);
        when(prescriptions.findAppointmentIdById(anyLong())).thenReturn(Optional.of(44L));
        when(appointments.findById(44L)).thenReturn(Optional.of(new Appointment()));
        stocks = mock(MedicineStockRepository.class);
        schedules = mock(ScheduleRepository.class);
        service = new HospitalServiceImpl(appointments, doctors, users, prescriptions,
                mock(LabTestRepository.class), stocks, mock(PasswordEncoder.class), mock(RoleRepository.class),
                schedules, mock(AuditService.class), Clock.systemUTC(), mock(jakarta.persistence.EntityManager.class));
    }

    @Test
    void repeatedDispensingDoesNotConsumeStockAgain() {
        Prescription prescription = new Prescription(new Appointment(), "Diagnosis", "Medicine");
        prescription.setDispensed(true);
        when(prescriptions.findById(1L)).thenReturn(Optional.of(prescription));
        MedicineStock stock = new MedicineStock("Medicine", 5);
        when(stocks.findByMedicineNameIgnoreCase("Medicine")).thenReturn(Optional.of(stock));
        when(prescriptions.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        assertSame(prescription, service.dispenseMedicine(1L));
        assertEquals(5, stock.getQuantity());
        verify(stocks, never()).save(any());
    }

    @Test
    void exhaustedStockCannotBeDispensed() {
        Prescription prescription = new Prescription(new Appointment(), "Diagnosis", "Medicine");
        when(prescriptions.findById(1L)).thenReturn(Optional.of(prescription));
        when(stocks.findByMedicineNameIgnoreCase("Medicine"))
                .thenReturn(Optional.of(new MedicineStock("Medicine", 0)));
        assertThrows(IllegalStateException.class, () -> service.dispenseMedicine(1L));
        assertFalse(prescription.isDispensed());
        verify(prescriptions, never()).save(any());
    }

    @Test
    void negativeStockIsRejectedBeforePersistence() {
        StockUpdateRequest request = new StockUpdateRequest();
        request.setMedicineName("Medicine");
        request.setQuantity(-1);
        assertThrows(IllegalArgumentException.class, () -> service.updateMedicineStock(request));
        verify(stocks, never()).save(any());
    }

    @Test
    void receptionistBookingPreservesSymptoms() {
        User patient = new User("Patient", "patient@example.com", "hash");
        patient.setId(1L);
        patient.addRole(new Role(RoleName.ROLE_PATIENT));
        Doctor doctor = new Doctor();
        doctor.setId(2L);
        when(users.findById(1L)).thenReturn(Optional.of(patient));
        when(doctors.findById(2L)).thenReturn(Optional.of(doctor));
        when(schedules.findByDoctorIdAndDate(eq(2L), any()))
                .thenReturn(Optional.of(new Schedule(doctor, LocalDate.now().plusDays(1), List.of("10:00"))));
        when(appointments.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        AppointmentBookingRequest request = new AppointmentBookingRequest();
        request.setDoctorId(2L);
        request.setDate(LocalDate.now().plusDays(1).toString());
        request.setSlot("10:00");
        request.setSymptoms("Headache");
        assertEquals("Headache", service.bookAppointmentForPatientByReceptionist(1L, request).getSymptoms());
    }

    @Test
    void doctorCannotViewAnUnrelatedPatientsHistory() {
        Doctor doctor = new Doctor();
        doctor.setId(2L);
        when(doctors.findByEmail("doctor@example.com")).thenReturn(Optional.of(doctor));
        when(appointments.findByPatientId(99L)).thenReturn(List.of());
        assertThrows(AccessDeniedException.class,
                () -> service.getPatientHistory(99L, "doctor@example.com"));
    }
}
