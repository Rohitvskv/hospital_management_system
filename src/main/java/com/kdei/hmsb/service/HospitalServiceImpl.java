package com.kdei.hmsb.service;

import com.kdei.hmsb.dto.*;
import com.kdei.hmsb.model.*;
import com.kdei.hmsb.repository.*;
import com.kdei.hmsb.exception.ConflictException;
import com.kdei.hmsb.exception.ResourceNotFoundException;
import com.kdei.hmsb.util.PageBounds;
import com.kdei.hmsb.util.PasswordPolicy;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

@Service
@Transactional(readOnly = true)
public class HospitalServiceImpl implements HospitalService {
    private final AppointmentRepository appointments;
    private final DoctorRepository doctors;
    private final UserRepository users;
    private final PrescriptionRepository prescriptions;
    private final LabTestRepository labTests;
    private final MedicineStockRepository stocks;
    private final PasswordEncoder passwordEncoder;
    private final RoleRepository roles;
    private final ScheduleRepository schedules;
    private final AuditService audit;
    private final Clock clock;
    private final EntityManager entityManager;

    public HospitalServiceImpl(AppointmentRepository appointments, DoctorRepository doctors,
                               UserRepository users, PrescriptionRepository prescriptions,
                               LabTestRepository labTests, MedicineStockRepository stocks,
                               PasswordEncoder passwordEncoder, RoleRepository roles,
                               ScheduleRepository schedules, AuditService audit, Clock clock, EntityManager entityManager) {
        this.appointments = appointments;
        this.doctors = doctors;
        this.users = users;
        this.prescriptions = prescriptions;
        this.labTests = labTests;
        this.stocks = stocks;
        this.passwordEncoder = passwordEncoder;
        this.roles = roles;
        this.schedules = schedules;
        this.audit = audit;
        this.clock = clock;
        this.entityManager = entityManager;
    }

    @Override
    public List<Appointment> getDoctorAppointmentsByEmail(String email, int page, int size) {
        Doctor doctor = doctors.findByEmail(email).orElseThrow(() -> new ResourceNotFoundException("Doctor not found"));
        return appointments.findByDoctorId(doctor.getId(), PageBounds.of(page, size));
    }

    @Override
    @Transactional
    public Prescription createOrUpdatePrescription(PrescriptionRequest request, String email) {
        Appointment appointment = ownedAppointment(request.getAppointmentId(), email);
        if (appointment.getStatus() == AppointmentStatus.CANCELLED) {
            throw new ConflictException("Cannot prescribe for a cancelled appointment");
        }
        Prescription prescription = prescriptions.findByAppointmentId(appointment.getId())
                .orElseGet(() -> new Prescription(appointment, request.getDiagnosis(), request.getMedicine()));
        if (prescription.isDispensed()) throw new ConflictException("A dispensed prescription cannot be changed");
        if (request.getItems() != null) {
            if (request.getItems().size() > 50) throw new IllegalArgumentException("Too many medication items");
            Set<Long> ids = new HashSet<>();
            for (MedicationItemRequest item : request.getItems()) {
                if (item == null || item.medicineStockId() == null || item.quantity() <= 0
                        || !ids.add(item.medicineStockId())) {
                    throw new IllegalArgumentException("Medication items must have unique stock IDs and positive quantities");
                }
            }
            List<PrescriptionItem> items = request.getItems().stream()
                    .sorted(Comparator.comparing(MedicationItemRequest::medicineStockId))
                    .map(item -> new PrescriptionItem(stocks.findById(item.medicineStockId())
                            .orElseThrow(() -> new ResourceNotFoundException("Medicine stock not found")),
                            item.quantity(), item.dosage())).toList();
            prescription.getItems().clear();
            prescription.getItems().addAll(items);
        }
        if (prescription.getItems().isEmpty() && (request.getMedicine() == null || request.getMedicine().isBlank())) {
            throw new IllegalArgumentException("At least one medication item or medicine name is required");
        }
        prescription.setDiagnosis(request.getDiagnosis());
        prescription.setMedicine(request.getMedicine());
        Prescription saved = prescriptions.save(prescription);
        audit.record("PRESCRIPTION_SAVED", "Prescription", saved.getId());
        return saved;
    }

    private Appointment ownedAppointment(Long id, String email) {
        Appointment appointment = appointments.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Appointment not found"));
        Doctor doctor = doctors.findByEmail(email).orElseThrow(() -> new AccessDeniedException("Doctor account not found"));
        if (!appointment.getDoctor().getId().equals(doctor.getId())) {
            throw new AccessDeniedException("Doctor does not own this appointment");
        }
        return appointment;
    }

    @Override
    @Transactional
    public LabTest requestLabTest(LabTestRequest request, String email) {
        Appointment appointment = ownedAppointment(request.getAppointmentId(), email);
        if (appointment.getStatus() == AppointmentStatus.CANCELLED) {
            throw new ConflictException("Cannot request tests for a cancelled appointment");
        }
        LabTest saved = labTests.save(new LabTest(appointment, request.getTestName()));
        audit.record("LAB_TEST_REQUESTED", "LabTest", saved.getId());
        return saved;
    }

    @Override
    @Transactional
    public List<Appointment> getPatientHistory(Long id, String email, int page, int size) {
        Doctor doctor = doctors.findByEmail(email).orElseThrow(() -> new AccessDeniedException("Doctor account not found"));
        if (!appointments.existsByPatientIdAndDoctorId(id, doctor.getId())) {
            throw new AccessDeniedException("Doctor is not treating this patient");
        }
        List<Appointment> history = appointments.findByPatientId(id, PageBounds.of(page, size));
        audit.record("PATIENT_HISTORY_VIEWED", "User", id);
        return history;
    }

    private User patient(String email) {
        return users.findByEmail(email).orElseThrow(() -> new ResourceNotFoundException("Patient not found"));
    }

    @Override
    @Transactional
    public Appointment bookAppointment(String email, AppointmentBookingRequest request) {
        return saveAppointment(patient(email), request);
    }

    @Override
    public List<Appointment> getPatientAppointments(String email, int page, int size) {
        return appointments.findByPatientId(patient(email).getId(), PageBounds.of(page, size));
    }

    @Override
    public List<Prescription> getPatientPrescriptions(String email, int page, int size) {
        return prescriptions.findByAppointmentPatientId(patient(email).getId(), PageBounds.of(page, size));
    }

    @Override
    public List<LabTest> getPatientLabResults(String email, int page, int size) {
        return labTests.findByAppointmentPatientId(patient(email).getId(), PageBounds.of(page, size));
    }

    @Override
    @Transactional
    public User registerPatientByReceptionist(ReceptionistPatientRequest request) {
        PasswordPolicy.validate(request.getPassword());
        String email = request.getEmail().strip().toLowerCase(Locale.ROOT);
        if (users.existsByEmail(email)) throw new ConflictException("Email already registered");
        User user = new User(request.getName(), email, passwordEncoder.encode(request.getPassword()));
        user.setPhone(request.getPhone());
        user.setAddress(request.getAddress());
        user.setPasswordChangeRequired(true);
        user.addRole(roles.findByName(RoleName.ROLE_PATIENT).orElseThrow());
        User saved = users.save(user);
        audit.record("PATIENT_REGISTERED", "User", saved.getId());
        return saved;
    }

    @Override
    @Transactional
    public Appointment bookAppointmentForPatientByReceptionist(Long id, AppointmentBookingRequest request) {
        User patient = users.findById(id).orElseThrow(() -> new ResourceNotFoundException("Patient not found"));
        return saveAppointment(patient, request);
    }

    private Appointment saveAppointment(User patient, AppointmentBookingRequest request) {
        if (patient.getRoles().stream().noneMatch(role -> role.getName() == RoleName.ROLE_PATIENT)) {
            throw new IllegalArgumentException("The selected user is not a patient");
        }
        LocalDate date = LocalDate.parse(request.getDate());
        if (date.isBefore(LocalDate.now(clock))) throw new IllegalArgumentException("Cannot book a past date");
        if (request.getSlot() == null || request.getSlot().isBlank()) throw new IllegalArgumentException("A slot is required");
        String slot = request.getSlot().strip();
        Doctor doctor = doctors.findById(request.getDoctorId()).orElseThrow(() -> new ResourceNotFoundException("Doctor not found"));
        Schedule schedule = schedules.findByDoctorIdAndDate(doctor.getId(), date)
                .orElseThrow(() -> new ConflictException("No schedule is available for this doctor and date"));
        if (!schedule.getSlots().contains(slot)) throw new ConflictException("The slot is not in the doctor's schedule");
        boolean occupied = appointments.findByDoctorIdAndDate(doctor.getId(), date).stream()
                .anyMatch(appointment -> appointment.getSlot().equals(slot) && appointment.getStatus() != AppointmentStatus.CANCELLED);
        if (occupied) throw new ConflictException("The doctor is already booked for this slot");
        Appointment saved = appointments.save(new Appointment(patient, doctor, date, slot, request.getSymptoms()));
        audit.record("APPOINTMENT_BOOKED", "Appointment", saved.getId());
        return saved;
    }

    @Override
    @Transactional
    public Appointment checkinAppointment(Long id, String status) {
        if (status == null) throw new IllegalArgumentException("A status is required");
        AppointmentStatus next = AppointmentStatus.valueOf(status);
        Appointment appointment = appointments.findById(id).orElseThrow(() -> new ResourceNotFoundException("Appointment not found"));
        AppointmentStatus current = appointment.getStatus();
        if (current == next) return appointment;
        boolean allowed = current == AppointmentStatus.SCHEDULED
                && (next == AppointmentStatus.CHECKED_IN || next == AppointmentStatus.CANCELLED)
                || current == AppointmentStatus.CHECKED_IN
                && (next == AppointmentStatus.COMPLETED || next == AppointmentStatus.CANCELLED);
        if (!allowed) throw new ConflictException("Invalid appointment status transition");
        appointment.setStatus(next);
        audit.record("APPOINTMENT_" + next.name(), "Appointment", id);
        return appointments.save(appointment);
    }

    @Override
    @Transactional
    public LabTest addLabResult(Long id, String result) {
        if (result == null || result.isBlank() || result.length() > 4000) throw new IllegalArgumentException("A lab result of at most 4000 characters is required");
        LabTest test = labTests.findById(id).orElseThrow(() -> new ResourceNotFoundException("Test not found"));
        if (test.getStatus() == LabTestStatus.COMPLETED && result.equals(test.getResult())) return test;
        if (test.getStatus() == LabTestStatus.CANCELLED || test.getStatus() == LabTestStatus.COMPLETED) {
            throw new ConflictException("Finalized lab tests cannot be changed");
        }
        test.setResult(result);
        test.setStatus(LabTestStatus.COMPLETED);
        audit.record("LAB_RESULT_RECORDED", "LabTest", id);
        return labTests.save(test);
    }

    @Override
    @Transactional
    public LabTest updateLabTestStatus(Long id, String status) {
        if (status == null) throw new IllegalArgumentException("A status is required");
        LabTestStatus next = LabTestStatus.valueOf(status);
        LabTest test = labTests.findById(id).orElseThrow(() -> new ResourceNotFoundException("Test not found"));
        LabTestStatus current = test.getStatus();
        if (current == next) return test;
        boolean allowed = current == LabTestStatus.PENDING && (next == LabTestStatus.IN_PROGRESS || next == LabTestStatus.CANCELLED)
                || current == LabTestStatus.IN_PROGRESS && (next == LabTestStatus.CANCELLED
                || next == LabTestStatus.COMPLETED && test.getResult() != null && !test.getResult().isBlank());
        if (!allowed) throw new ConflictException("Invalid lab status transition or missing result");
        test.setStatus(next);
        audit.record("LAB_TEST_" + next.name(), "LabTest", id);
        return labTests.save(test);
    }

    @Override
    public List<LabTest> getPendingLabTests(int page, int size) {
        return labTests.findByStatus(LabTestStatus.PENDING, PageBounds.of(page, size));
    }

    @Override
    @Transactional
    public Prescription dispenseMedicine(Long id) {
        Long appointmentId = prescriptions.findAppointmentIdById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Prescription not found"));
        // Use the same appointment -> prescription -> stock lock order as order creation.
        Appointment appointment = appointments.findById(appointmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Appointment not found"));
        entityManager.refresh(appointment, LockModeType.PESSIMISTIC_WRITE);
        Prescription prescription = prescriptions.findById(id).orElseThrow(() -> new ResourceNotFoundException("Prescription not found"));
        entityManager.refresh(prescription, LockModeType.PESSIMISTIC_WRITE);
        if (prescription.isDispensed()) return prescription;
        if (appointment.getStatus() == AppointmentStatus.CANCELLED) {
            throw new ConflictException("Cannot dispense for a cancelled appointment");
        }
        Map<MedicineStock, Integer> quantities = new LinkedHashMap<>();
        if (prescription.getItems().isEmpty()) {
            String name = prescription.getMedicine();
            if (name == null || name.isBlank()) throw new ConflictException("A known medicine or medication items are required");
            MedicineStock stock = stocks.findByMedicineNameIgnoreCase(name.strip())
                    .orElseThrow(() -> new ConflictException("Medicine text must match known inventory or use medication items"));
            quantities.put(stock, 1);
        } else {
            prescription.getItems().stream().sorted(Comparator.comparing(item -> item.getMedicineStock().getId()))
                    .forEach(item -> quantities.put(stocks.findById(item.getMedicineStock().getId())
                            .orElseThrow(() -> new ResourceNotFoundException("Medicine stock not found")), item.getQuantity()));
        }
        // Eagerly loaded items may already have cached stock in this persistence context.
        // Acquiring a lock alone does not refresh that cached quantity after another commit.
        quantities.keySet().forEach(stock -> entityManager.refresh(stock, LockModeType.PESSIMISTIC_WRITE));
        quantities.forEach((stock, quantity) -> {
            if (quantity <= 0 || stock.getQuantity() < quantity) throw new ConflictException("Insufficient medicine stock");
        });
        quantities.forEach((stock, quantity) -> {
            stock.setQuantity(stock.getQuantity() - quantity);
            stocks.save(stock);
        });
        prescription.setDispensed(true);
        audit.record("PRESCRIPTION_DISPENSED", "Prescription", id);
        return prescriptions.save(prescription);
    }

    @Override
    @Transactional
    public MedicineStock updateMedicineStock(StockUpdateRequest request) {
        if (request.getQuantity() == null || request.getQuantity() < 0 || request.getMedicineName() == null
                || request.getMedicineName().isBlank() || request.getMedicineName().strip().length() > 255) {
            throw new IllegalArgumentException("A medicine name and nonnegative quantity are required");
        }
        String name = request.getMedicineName().strip();
        MedicineStock stock = stocks.findByMedicineNameIgnoreCase(name).orElseGet(() -> new MedicineStock(name, 0));
        stock.setQuantity(request.getQuantity());
        MedicineStock saved = stocks.save(stock);
        audit.record("STOCK_UPDATED", "MedicineStock", saved.getId());
        return saved;
    }

    @Override
    public List<Prescription> getPrescriptionsToDispense(int page, int size) {
        return prescriptions.findByDispensedFalse(PageBounds.of(page, size));
    }

    @Override
    public List<MedicineStock> getMedicineStock(int page, int size, boolean availableOnly) {
        return availableOnly ? stocks.findByQuantityGreaterThan(0, PageBounds.of(page, size))
                : stocks.findAll(PageBounds.of(page, size)).getContent();
    }
}
