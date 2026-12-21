package com.kdei.hmsb.service;

import com.kdei.hmsb.dto.DepartmentRequest;
import com.kdei.hmsb.dto.DoctorRequest;
import com.kdei.hmsb.dto.ScheduleRequest;
import com.kdei.hmsb.model.*;
import com.kdei.hmsb.repository.*;
import com.kdei.hmsb.exception.ResourceNotFoundException;
import com.kdei.hmsb.exception.ConflictException;
import jakarta.transaction.Transactional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.time.Clock;
import java.util.Locale;
import com.kdei.hmsb.util.PasswordPolicy;
import com.kdei.hmsb.util.PageBounds;

@Service
public class AdminServiceImpl implements AdminService {
    private final DoctorRepository doctorRepository;
    private final DepartmentRepository departmentRepository;
    private final ScheduleRepository scheduleRepository;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final AppointmentRepository appointments;
    private final AuditService audit;
    private final Clock clock;

    public AdminServiceImpl(DoctorRepository doctorRepository,
                            DepartmentRepository departmentRepository,
                            ScheduleRepository scheduleRepository,
                            UserRepository userRepository,
                            RoleRepository roleRepository,
                            PasswordEncoder passwordEncoder, AppointmentRepository appointments,
                            AuditService audit, Clock clock) {
        this.doctorRepository = doctorRepository;
        this.departmentRepository = departmentRepository;
        this.scheduleRepository = scheduleRepository;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.appointments = appointments;
        this.audit = audit;
        this.clock = clock;
    }


    @Transactional
    public Doctor addDoctor(DoctorRequest req) {
        req.setEmail(req.getEmail().strip().toLowerCase(Locale.ROOT));
        Department dept = departmentRepository.findById(req.getDepartmentId())
                .orElseThrow(() -> new ResourceNotFoundException("Department not found: " + req.getDepartmentId()));

        // Create or reuse User for doctor so doctor can log in
        Optional<User> existingUserOpt = userRepository.findByEmail(req.getEmail());
        User user;
        Role doctorRole = roleRepository.findByName(RoleName.ROLE_DOCTOR)
                .orElseGet(() -> roleRepository.save(new Role(RoleName.ROLE_DOCTOR)));

        if (existingUserOpt.isPresent()) {
            user = existingUserOpt.get();
            // ensure the user has ROLE_DOCTOR
            boolean hasDoctorRole = user.getRoles().stream().anyMatch(r -> r.getName() == RoleName.ROLE_DOCTOR);
            if (!hasDoctorRole) {
                user.addRole(doctorRole);
                userRepository.save(user);
            }
        } else {
            String plainPassword = generateRandomPassword(16);
            user = new User(req.getName(), req.getEmail(), passwordEncoder.encode(plainPassword));
            user.setPhone(req.getPhone());
            // no address provided here - can be set later
            user.addRole(doctorRole);
            user.setPasswordChangeRequired(true);
            user = userRepository.save(user);
            // NOTE: we do not expose the plain password here. Consider returning it to the caller
            // or sending an email to the doctor to set a password. For now, an admin can reset it later.
        }

        Doctor d = new Doctor(req.getName(), req.getSpecialization(), req.getEmail(), req.getPhone(), dept);
        d.setUser(user);
        Doctor saved = doctorRepository.save(d);
        audit.record("DOCTOR_CREATED", "Doctor", saved.getId());
        return saved;
    }
    @Transactional
    public String resetUserPassword(Long userId, String newPlainPassword) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        String plain;
        if (newPlainPassword == null || newPlainPassword.isBlank()) {
            plain = generateRandomPassword(16);
        } else {
            PasswordPolicy.validate(newPlainPassword);
            plain = newPlainPassword;
        }
        user.setPassword(passwordEncoder.encode(plain));
        user.setPasswordChangeRequired(true);
        user.invalidateTokens();
        userRepository.save(user);
        audit.record("PASSWORD_RESET", "User", userId);
        return plain;
    }

    @Transactional
    public Doctor updateDoctor(Long id, DoctorRequest req) {
        req.setEmail(req.getEmail().strip().toLowerCase(Locale.ROOT));
        Doctor d = doctorRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Doctor not found: " + id));
        d.setName(req.getName());
        d.setSpecialization(req.getSpecialization());
        d.setEmail(req.getEmail());
        d.setPhone(req.getPhone());
        if (req.getDepartmentId() != null) {
            Department dept = departmentRepository.findById(req.getDepartmentId())
                    .orElseThrow(() -> new ResourceNotFoundException("Department not found: " + req.getDepartmentId()));
            d.setDepartment(dept);
        }

        // If email changed, update linked user email if present and no conflict
        User linked = d.getUser();
        if (linked != null) {
            linked.setName(req.getName());
            linked.setPhone(req.getPhone());
        }
        if (linked != null && !linked.getEmail().equals(req.getEmail())) {
            if (userRepository.existsByEmail(req.getEmail())) {
                throw new ConflictException("Email already in use: " + req.getEmail());
            }
            linked.setEmail(req.getEmail());
            userRepository.save(linked);
            d.setUser(linked);
        }

        Doctor saved = doctorRepository.save(d);
        audit.record("DOCTOR_UPDATED", "Doctor", saved.getId());
        return saved;
    }


    @Transactional
    public void deleteDoctor(Long id) {
        if (!doctorRepository.existsById(id)) {
            throw new ResourceNotFoundException("Doctor not found: " + id);
        }
        // optionally delete linked user? For safety we will not remove the User automatically.
        // If you want to delete the user as well, uncomment below.
        /*
        doctorRepository.findById(id).ifPresent(d -> {
            if (d.getUser() != null) {
                userRepository.deleteById(d.getUser().getId());
            }
        });
         */
        doctorRepository.deleteById(id);
        audit.record("DOCTOR_DELETED", "Doctor", id);
    }


    @Transactional
    public Department addDepartment(DepartmentRequest req) {
        if (departmentRepository.findByName(req.getName()).isPresent()) {
            throw new ConflictException("Department already exists: " + req.getName());
        }
        Department d = new Department(req.getName(), req.getDescription());
        Department saved = departmentRepository.save(d);
        audit.record("DEPARTMENT_CREATED", "Department", saved.getId());
        return saved;
    }


    public List<Department> getAllDepartments() {
        return getAllDepartments(0, 50);
    }

    @Override
    public List<Department> getAllDepartments(int page, int size) {
        return departmentRepository.findAll(PageBounds.of(page, size)).getContent();
    }


    @Transactional
    public Schedule createSchedule(ScheduleRequest req) {
        LocalDate date = LocalDate.parse(req.getDate());
        if (date.isBefore(LocalDate.now(clock)) || req.getSlots() == null || req.getSlots().isEmpty()
                || req.getSlots().stream().anyMatch(slot -> slot == null || slot.isBlank() || slot.strip().length() > 255)) {
            throw new IllegalArgumentException("A current/future date and nonblank slots are required");
        }
        List<String> slots = req.getSlots().stream().map(String::strip).distinct().toList();
        Doctor doctor = doctorRepository.findById(req.getDoctorId())
                .orElseThrow(() -> new ResourceNotFoundException("Doctor not found: " + req.getDoctorId()));
        boolean removesBooking = appointments.findByDoctorIdAndDate(doctor.getId(), date).stream()
                .anyMatch(appointment -> appointment.getStatus() != AppointmentStatus.CANCELLED
                        && !slots.contains(appointment.getSlot()));
        if (removesBooking) throw new ConflictException("Cannot remove a slot with an active appointment");
        // Reuse the row so inserts cannot race an unflushed delete of the same unique key.
        Schedule schedule = scheduleRepository.findByDoctorIdAndDate(doctor.getId(), date)
                .orElseGet(() -> new Schedule(doctor, date, slots));
        schedule.setSlots(new java.util.ArrayList<>(slots));
        Schedule saved = scheduleRepository.save(schedule);
        audit.record("SCHEDULE_UPDATED", "Schedule", saved.getId());
        return saved;
    }


    @Transactional
    public void assignRoleToUser(Long userId, String roleName) {
        com.kdei.hmsb.model.User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        String normalized = roleName.trim().toUpperCase();
        RoleName rn;
        try {
            if (!normalized.startsWith("ROLE_")) {
                normalized = "ROLE_" + normalized;
            }
            rn = RoleName.valueOf(normalized);
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid role: " + roleName);
        }
        Role role = roleRepository.findByName(rn).orElseGet(() -> roleRepository.save(new Role(rn)));
        user.addRole(role);
        userRepository.save(user);
        audit.record("USER_ROLE_ASSIGNED", "User", userId);
    }

    // ---------------------
    private String generateRandomPassword(int length) {
        final String chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789@#$%&*";
        SecureRandom rnd = new SecureRandom();
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(chars.charAt(rnd.nextInt(chars.length())));
        }
        return sb.toString();
    }
}
