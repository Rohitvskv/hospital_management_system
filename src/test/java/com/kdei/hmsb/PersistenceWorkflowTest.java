package com.kdei.hmsb;

import com.kdei.hmsb.dto.AppointmentBookingRequest;
import com.kdei.hmsb.dto.PrescriptionRequest;
import com.kdei.hmsb.dto.ScheduleRequest;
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
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class PersistenceWorkflowTest extends PostgresTestSupport {
    @Autowired private HospitalService hospital;
    @Autowired private AdminService admin;
    @Autowired private UserRepository users;
    @Autowired private RoleRepository roles;
    @Autowired private DoctorRepository doctors;
    @Autowired private AppointmentRepository appointments;
    @Autowired private PrescriptionRepository prescriptions;
    @Autowired private MedicineStockRepository stocks;
    @Autowired private PlatformTransactionManager transactions;

    @Test
    void simultaneousBookingsCannotReserveTheSameDoctorSlot() throws Exception {
        Doctor doctor = doctor();
        User first = patient();
        User second = patient();
        AppointmentBookingRequest request = booking(doctor, "10:00");
        List<Boolean> outcomes = race(
                () -> tryBooking(first.getId(), request),
                () -> tryBooking(second.getId(), request));
        assertEquals(1, outcomes.stream().filter(Boolean::booleanValue).count());
        assertEquals(1, appointments.findByDoctorId(doctor.getId()).size());
    }

    @Test
    void simultaneousRetriesDispenseOnlyOnce() throws Exception {
        Prescription prescription = prescription(doctor(), "10:00", 2);
        List<Boolean> outcomes = race(
                () -> hospital.dispenseMedicine(prescription.getId()).isDispensed(),
                () -> hospital.dispenseMedicine(prescription.getId()).isDispensed());
        assertEquals(List.of(true, true), outcomes);
        assertEquals(1, stockFor(prescription).getQuantity());
    }

    @Test
    void differentPrescriptionsCannotConsumeTheSameLastUnit() throws Exception {
        Doctor doctor = doctor();
        Prescription first = prescription(doctor, "10:00", 1);
        Appointment appointment = appointments.save(new Appointment(patient(), doctor, date(), "11:00", null));
        Prescription second = prescriptions.save(new Prescription(appointment, "Diagnosis", first.getMedicine()));
        List<Boolean> outcomes = race(() -> tryDispensing(first.getId()), () -> tryDispensing(second.getId()));
        assertEquals(1, outcomes.stream().filter(Boolean::booleanValue).count());
        assertEquals(0, stockFor(first).getQuantity());
        long dispensed = prescriptions.findAllById(List.of(first.getId(), second.getId())).stream()
                .filter(Prescription::isDispensed).count();
        assertEquals(1, dispensed);
    }

    @Test
    void structuredDispensingRefreshesStockLoadedBeforeTheLock() throws Exception {
        Doctor doctor = doctor();
        Prescription first = prescription(doctor, "10:00", 1);
        MedicineStock stock = stockFor(first);
        first.getItems().add(new PrescriptionItem(stock, 1, null));
        prescriptions.save(first);
        Appointment appointment = appointments.save(new Appointment(patient(), doctor, date(), "11:00", null));
        Prescription second = new Prescription(appointment, "Diagnosis", stock.getMedicineName());
        second.getItems().add(new PrescriptionItem(stock, 1, null));
        Long secondId = prescriptions.save(second).getId();
        CyclicBarrier bothRead = new CyclicBarrier(2);
        java.util.function.Function<Long, Boolean> dispense = id -> {
            try {
                return new TransactionTemplate(transactions).execute(status -> {
                    stocks.findAllById(List.of(stock.getId()));
                    try { bothRead.await(5, TimeUnit.SECONDS); }
                    catch (Exception exception) { throw new IllegalStateException(exception); }
                    return hospital.dispenseMedicine(id).isDispensed();
                });
            } catch (ConflictException exception) { return false; }
        };
        List<Boolean> outcomes = race(() -> dispense.apply(first.getId()), () -> dispense.apply(secondId));
        assertEquals(1, outcomes.stream().filter(Boolean::booleanValue).count());
        assertEquals(0, stockFor(first).getQuantity());
        assertEquals(1, prescriptions.findAllById(List.of(first.getId(), secondId)).stream().filter(Prescription::isDispensed).count());
    }

    @Test
    void retriesRefreshThePreviouslyLoadedDispensedFlag() throws Exception {
        Prescription prescription = prescription(doctor(), "10:00", 2);
        CyclicBarrier bothRead = new CyclicBarrier(2);
        Supplier<Boolean> dispense = () -> new TransactionTemplate(transactions).execute(status -> {
            prescriptions.findAllById(List.of(prescription.getId()));
            try { bothRead.await(5, TimeUnit.SECONDS); }
            catch (Exception exception) { throw new IllegalStateException(exception); }
            return hospital.dispenseMedicine(prescription.getId()).isDispensed();
        });
        assertEquals(List.of(true, true), race(dispense, dispense));
        assertEquals(1, stockFor(prescription).getQuantity());
    }

    @Test
    void aPreviouslyLoadedAppointmentCannotBypassCancellation() {
        Prescription prescription = prescription(doctor(), "10:00", 2);
        new TransactionTemplate(transactions).executeWithoutResult(outer -> {
            prescriptions.findAllById(List.of(prescription.getId()));
            TransactionTemplate independent = new TransactionTemplate(transactions);
            independent.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            independent.executeWithoutResult(inner -> hospital.checkinAppointment(prescription.getAppointment().getId(), "CANCELLED"));
            assertThrows(ConflictException.class, () -> hospital.dispenseMedicine(prescription.getId()));
            outer.setRollbackOnly();
        });
        assertEquals(2, stockFor(prescription).getQuantity());
    }

    @Test
    void transactionFailureRollsBackInventoryAndPrescriptionTogether() {
        Prescription prescription = prescription(doctor(), "10:00", 2);
        assertThrows(IllegalStateException.class, () -> new TransactionTemplate(transactions).executeWithoutResult(status -> {
            hospital.dispenseMedicine(prescription.getId());
            throw new IllegalStateException("Simulated downstream failure");
        }));
        assertEquals(2, stockFor(prescription).getQuantity());
        assertFalse(prescriptions.findAllById(List.of(prescription.getId())).getFirst().isDispensed());
    }

    @Test
    void repeatedScheduleCreationUpdatesTheExistingRow() {
        Doctor doctor = doctor();
        Schedule first = admin.createSchedule(new ScheduleRequest(doctor.getId(), date().toString(), List.of("10:00")));
        Schedule second = admin.createSchedule(new ScheduleRequest(doctor.getId(), date().toString(), List.of("11:00")));
        assertEquals(first.getId(), second.getId());
        assertEquals(List.of("11:00"), second.getSlots());
    }

    @Test
    void doctorCanReadHistoryOnlyForPatientsTheyTreat() {
        Doctor treatingDoctor = doctor();
        Doctor otherDoctor = doctor();
        User patient = patient();
        assertThrows(AccessDeniedException.class,
                () -> hospital.getPatientHistory(patient.getId(), treatingDoctor.getEmail()));
        appointments.save(new Appointment(patient, treatingDoctor, date(), "10:00", null));
        appointments.save(new Appointment(patient, otherDoctor, date(), "11:00", null));
        assertEquals(2, hospital.getPatientHistory(patient.getId(), treatingDoctor.getEmail()).size());
    }

    @Test
    void prescriptionUpsertKeepsItsIdentityAndRejectsChangesAfterDispensing() {
        Doctor doctor = doctor();
        Appointment appointment = appointments.save(new Appointment(patient(), doctor, date(), "10:00", null));
        PrescriptionRequest request = new PrescriptionRequest();
        request.setAppointmentId(appointment.getId());
        request.setDiagnosis("Initial diagnosis");
        String medicine = "Known-medicine-" + UUID.randomUUID();
        stocks.save(new MedicineStock(medicine, 5));
        request.setMedicine(medicine);
        Prescription first = hospital.createOrUpdatePrescription(request, doctor.getEmail());
        request.setDiagnosis("Updated diagnosis");
        Prescription updated = hospital.createOrUpdatePrescription(request, doctor.getEmail());
        assertEquals(first.getId(), updated.getId());
        assertEquals("Updated diagnosis", updated.getDiagnosis());
        hospital.dispenseMedicine(updated.getId());
        assertThrows(ConflictException.class,
                () -> hospital.createOrUpdatePrescription(request, doctor.getEmail()));
    }

    private boolean tryBooking(Long patientId, AppointmentBookingRequest request) {
        try {
            hospital.bookAppointmentForPatientByReceptionist(patientId, request);
            return true;
        } catch (ConflictException exception) {
            return false;
        }
    }

    private boolean tryDispensing(Long prescriptionId) {
        try {
            hospital.dispenseMedicine(prescriptionId);
            return true;
        } catch (ConflictException exception) {
            return false;
        }
    }

    private List<Boolean> race(Supplier<Boolean> first, Supplier<Boolean> second) throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> a = executor.submit(() -> runConcurrent(first, ready, start));
            Future<Boolean> b = executor.submit(() -> runConcurrent(second, ready, start));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            return List.of(a.get(15, TimeUnit.SECONDS), b.get(15, TimeUnit.SECONDS));
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    private boolean runConcurrent(Supplier<Boolean> work, CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new TimeoutException("Concurrent test did not start");
        }
        return work.get();
    }

    private User patient() {
        User patient = new User("Test Patient", UUID.randomUUID() + "@example.com", "unused-test-hash");
        patient.addRole(roles.findByName(RoleName.ROLE_PATIENT).orElseThrow());
        return users.save(patient);
    }

    private Doctor doctor() {
        Doctor doctor = doctors.save(new Doctor("Test Doctor", "Test", UUID.randomUUID() + "@example.com", null, null));
        admin.createSchedule(new ScheduleRequest(doctor.getId(), date().toString(), List.of("10:00", "11:00")));
        return doctor;
    }

    private Prescription prescription(Doctor doctor, String slot, int quantity) {
        String medicine = "Medicine-" + UUID.randomUUID();
        stocks.save(new MedicineStock(medicine, quantity));
        Appointment appointment = appointments.save(new Appointment(patient(), doctor, date(), slot, null));
        return prescriptions.save(new Prescription(appointment, "Diagnosis", medicine));
    }

    private MedicineStock stockFor(Prescription prescription) {
        return stocks.findAll().stream().filter(stock -> stock.getMedicineName().equals(prescription.getMedicine()))
                .findFirst().orElseThrow();
    }

    private AppointmentBookingRequest booking(Doctor doctor, String slot) {
        AppointmentBookingRequest request = new AppointmentBookingRequest();
        request.setDoctorId(doctor.getId());
        request.setDate(date().toString());
        request.setSlot(slot);
        return request;
    }

    private LocalDate date() {
        return LocalDate.now().plusDays(1);
    }
}
