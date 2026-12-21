package com.kdei.hmsb;

import com.kdei.hmsb.dto.*;
import com.kdei.hmsb.exception.ConflictException;
import com.kdei.hmsb.model.*;
import com.kdei.hmsb.repository.*;
import com.kdei.hmsb.service.AdminService;
import com.kdei.hmsb.service.HospitalService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class WorkflowRulesTest extends PostgresTestSupport {
    @Autowired private HospitalService hospital;
    @Autowired private AdminService admin;
    @Autowired private UserRepository users;
    @Autowired private RoleRepository roles;
    @Autowired private DoctorRepository doctors;
    @Autowired private AppointmentRepository appointments;
    @Autowired private PrescriptionRepository prescriptions;
    @Autowired private MedicineStockRepository stocks;
    @Autowired private LabTestRepository labs;
    @Autowired private AuditEventRepository audit;
    @Autowired private PlatformTransactionManager transactions;
    @Autowired private jakarta.persistence.EntityManagerFactory entityManagerFactory;

    @Test
    void bookingRequiresAPublishedSlotAndRejectsPastDates() {
        Doctor doctor = doctors.save(new Doctor("Doctor", null, UUID.randomUUID() + "@example.test", null, null));
        User patient = patient();
        AppointmentBookingRequest request = booking(doctor, "10:00");
        assertThrows(ConflictException.class, () -> hospital.bookAppointment(patient.getEmail(), request));
        admin.createSchedule(new ScheduleRequest(doctor.getId(), date().toString(), List.of("11:00")));
        assertThrows(ConflictException.class, () -> hospital.bookAppointment(patient.getEmail(), request));
        request.setDate(LocalDate.now().minusDays(1).toString());
        assertThrows(IllegalArgumentException.class, () -> hospital.bookAppointment(patient.getEmail(), request));
    }

    @Test
    void cancelledBookingFreesTheSlotForTheSamePatient() {
        Doctor doctor = doctor();
        User patient = patient();
        AppointmentBookingRequest request = booking(doctor, "10:00");
        Appointment first = hospital.bookAppointment(patient.getEmail(), request);
        hospital.checkinAppointment(first.getId(), "CANCELLED");
        Appointment second = hospital.bookAppointment(patient.getEmail(), request);
        assertNotEquals(first.getId(), second.getId());
        assertThrows(ConflictException.class, () -> hospital.checkinAppointment(first.getId(), "SCHEDULED"));
    }

    @Test
    void appointmentTransitionsRequireCheckinAndKeepFinalStatesFinal() {
        Appointment appointment = appointment(doctor());
        assertThrows(ConflictException.class, () -> hospital.checkinAppointment(appointment.getId(), "COMPLETED"));
        hospital.checkinAppointment(appointment.getId(), "CHECKED_IN");
        assertEquals(AppointmentStatus.COMPLETED, hospital.checkinAppointment(appointment.getId(), "COMPLETED").getStatus());
        assertEquals(AppointmentStatus.COMPLETED, hospital.checkinAppointment(appointment.getId(), "COMPLETED").getStatus());
        assertThrows(ConflictException.class, () -> hospital.checkinAppointment(appointment.getId(), "CANCELLED"));
    }

    @Test
    void scheduleChangesCannotRemoveAnOccupiedSlot() {
        Doctor doctor = doctor();
        hospital.bookAppointment(patient().getEmail(), booking(doctor, "10:00"));
        assertThrows(ConflictException.class,
                () -> admin.createSchedule(new ScheduleRequest(doctor.getId(), date().toString(), List.of("11:00"))));
    }

    @Test
    void structuredMedicationUsesExplicitQuantitiesAndRetryIsIdempotent() {
        Doctor doctor = doctor();
        Appointment appointment = appointment(doctor);
        MedicineStock first = stock(10);
        MedicineStock second = stock(5);
        PrescriptionRequest request = prescription(appointment, List.of(
                new MedicationItemRequest(first.getId(), 3, "Clinician instructions"),
                new MedicationItemRequest(second.getId(), 2, "Clinician instructions")));
        Prescription prescription = hospital.createOrUpdatePrescription(request, doctor.getEmail());
        hospital.dispenseMedicine(prescription.getId());
        hospital.dispenseMedicine(prescription.getId());
        assertEquals(7, quantity(first));
        assertEquals(3, quantity(second));
    }

    @Test
    void insufficientItemPreventsAllInventoryChanges() {
        Doctor doctor = doctor();
        MedicineStock first = stock(10);
        MedicineStock second = stock(1);
        Prescription prescription = hospital.createOrUpdatePrescription(prescription(appointment(doctor), List.of(
                new MedicationItemRequest(first.getId(), 3, null),
                new MedicationItemRequest(second.getId(), 2, null))), doctor.getEmail());
        assertThrows(ConflictException.class, () -> hospital.dispenseMedicine(prescription.getId()));
        assertEquals(10, quantity(first));
        assertEquals(1, quantity(second));
        assertFalse(prescriptions.findAllById(List.of(prescription.getId())).getFirst().isDispensed());
    }

    @Test
    void unknownFreeTextCannotBypassInventory() {
        Prescription prescription = prescriptions.save(new Prescription(appointment(doctor()), "Diagnosis", "Unmapped-" + UUID.randomUUID()));
        assertThrows(ConflictException.class, () -> hospital.dispenseMedicine(prescription.getId()));
    }

    @Test
    void duplicateMedicationItemsAreRejected() {
        Doctor doctor = doctor();
        MedicineStock stock = stock(10);
        MedicationItemRequest item = new MedicationItemRequest(stock.getId(), 1, null);
        assertThrows(IllegalArgumentException.class,
                () -> hospital.createOrUpdatePrescription(prescription(appointment(doctor), List.of(item, item)), doctor.getEmail()));
    }

    @Test
    void labCompletionRequiresResultAndFinalizedResultsAreProtected() {
        LabTest test = labs.save(new LabTest(appointment(doctor()), "Test"));
        hospital.updateLabTestStatus(test.getId(), "IN_PROGRESS");
        assertThrows(ConflictException.class, () -> hospital.updateLabTestStatus(test.getId(), "COMPLETED"));
        hospital.addLabResult(test.getId(), "Result");
        assertEquals("Result", hospital.addLabResult(test.getId(), "Result").getResult());
        assertThrows(ConflictException.class, () -> hospital.addLabResult(test.getId(), "Different result"));
        assertThrows(ConflictException.class, () -> hospital.updateLabTestStatus(test.getId(), "PENDING"));
        LabTest cancelled = labs.save(new LabTest(appointment(doctor()), "Test"));
        hospital.updateLabTestStatus(cancelled.getId(), "CANCELLED");
        assertThrows(ConflictException.class, () -> hospital.addLabResult(cancelled.getId(), "Result"));
    }

    @Test
    void patientListsUseStableBoundedPagination() {
        Doctor doctor = doctor();
        User patient = patient();
        Appointment first = appointments.save(new Appointment(patient, doctor, date(), "10:00", null));
        Appointment second = appointments.save(new Appointment(patient, doctor, date(), "11:00", null));
        assertEquals(first.getId(), hospital.getPatientAppointments(patient.getEmail(), 0, 1).getFirst().getId());
        assertEquals(second.getId(), hospital.getPatientAppointments(patient.getEmail(), 1, 1).getFirst().getId());
        assertThrows(IllegalArgumentException.class, () -> hospital.getPatientAppointments(patient.getEmail(), 0, 101));
    }

    @Test
    void auditAndInventoryParticipateInTheSameRollback() {
        MedicineStock stock = stock(5);
        Prescription prescription = prescriptions.save(new Prescription(appointment(doctor()), "Diagnosis", stock.getMedicineName()));
        long count = audit.count();
        assertThrows(IllegalStateException.class, () -> new TransactionTemplate(transactions).executeWithoutResult(status -> {
            hospital.dispenseMedicine(prescription.getId());
            throw new IllegalStateException("Injected failure");
        }));
        assertEquals(count, audit.count());
        assertEquals(5, quantity(stock));
    }

    @Test
    void pagedPrescriptionReadsUseBoundedQueries() {
        Doctor doctor = doctor();
        User patient = patient();
        for (int index = 0; index < 24; index++) {
            Appointment appointment = appointments.save(new Appointment(patient, doctor, date(), "batch-" + index, null));
            prescriptions.save(new Prescription(appointment, "Diagnosis", "Medication instructions"));
        }
        var statistics = entityManagerFactory.unwrap(org.hibernate.SessionFactory.class).getStatistics();
        boolean previouslyEnabled = statistics.isStatisticsEnabled();
        statistics.setStatisticsEnabled(true);
        statistics.clear();
        long started = System.nanoTime();
        try {
            assertEquals(20, hospital.getPatientPrescriptions(patient.getEmail(), 0, 20).size());
            long queries = statistics.getPrepareStatementCount();
            assertTrue(queries <= 15, "Paged reads should batch associated records; observed queries: " + queries);
            System.out.println("PERFORMANCE_SMOKE rows=20 queries=" + queries + " elapsedMillis=" + (System.nanoTime() - started) / 1_000_000);
        } finally {
            statistics.setStatisticsEnabled(previouslyEnabled);
        }
    }

    private LocalDate date() { return LocalDate.now().plusDays(1); }
    private Doctor doctor() {
        Doctor doctor = doctors.save(new Doctor("Doctor", null, UUID.randomUUID() + "@example.test", null, null));
        admin.createSchedule(new ScheduleRequest(doctor.getId(), date().toString(), List.of("10:00", "11:00")));
        return doctor;
    }
    private User patient() {
        User user = new User("Patient", UUID.randomUUID() + "@example.test", "unused-test-hash");
        user.addRole(roles.findByName(RoleName.ROLE_PATIENT).orElseThrow());
        return users.save(user);
    }
    private Appointment appointment(Doctor doctor) { return appointments.save(new Appointment(patient(), doctor, date(), "10:00", null)); }
    private MedicineStock stock(int quantity) { return stocks.save(new MedicineStock("Medicine-" + UUID.randomUUID(), quantity)); }
    private int quantity(MedicineStock stock) { return stocks.findAllById(List.of(stock.getId())).getFirst().getQuantity(); }
    private AppointmentBookingRequest booking(Doctor doctor, String slot) {
        AppointmentBookingRequest request = new AppointmentBookingRequest();
        request.setDoctorId(doctor.getId()); request.setDate(date().toString()); request.setSlot(slot);
        return request;
    }
    private PrescriptionRequest prescription(Appointment appointment, List<MedicationItemRequest> items) {
        PrescriptionRequest request = new PrescriptionRequest();
        request.setAppointmentId(appointment.getId()); request.setDiagnosis("Diagnosis"); request.setItems(items);
        return request;
    }
}
