package com.kdei.hmsb.Controller;

import com.kdei.hmsb.dto.LabTestRequest;
import com.kdei.hmsb.dto.PrescriptionRequest;
import com.kdei.hmsb.model.Appointment;
import com.kdei.hmsb.model.LabTest;
import com.kdei.hmsb.model.Prescription;
import com.kdei.hmsb.service.HospitalService;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/doctor")
public class DoctorController {
    private final HospitalService hospitalService;

    public DoctorController(HospitalService hospitalService) {
        this.hospitalService = hospitalService;
    }

    @PreAuthorize("hasRole('DOCTOR')")
    @GetMapping("/appointments")
    public ResponseEntity<List<Appointment>> getAppointments(Authentication auth, @RequestParam(defaultValue = "0") int page,
                                                            @RequestParam(defaultValue = "50") int size) {
        String email = auth.getName();
        return ResponseEntity.ok(hospitalService.getDoctorAppointmentsByEmail(email, page, size));
    }

    @PreAuthorize("hasRole('DOCTOR')")
    @PostMapping("/prescriptions")
    public ResponseEntity<Prescription> addPrescription(@Valid @RequestBody PrescriptionRequest req, Authentication auth) {
        String email = auth.getName();
        Prescription p = hospitalService.createOrUpdatePrescription(req, email);
        return ResponseEntity.ok(p);
    }

    @PreAuthorize("hasRole('DOCTOR')")
    @PostMapping("/lab-tests")
    public ResponseEntity<LabTest> requestLabTest(@Valid @RequestBody LabTestRequest req, Authentication auth) {
        String email = auth.getName();
        LabTest t = hospitalService.requestLabTest(req, email);
        return ResponseEntity.ok(t);
    }

    @PreAuthorize("hasRole('DOCTOR')")
    @GetMapping("/patients/{patientId}/history")
    public ResponseEntity<List<Appointment>> getPatientHistory(@PathVariable Long patientId, Authentication auth,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
        String email = auth.getName();
        return ResponseEntity.ok(hospitalService.getPatientHistory(patientId, email, page, size));
    }

    @PreAuthorize("hasRole('DOCTOR')")
    @GetMapping("/medicines")
    public List<com.kdei.hmsb.model.MedicineStock> medicines(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return hospitalService.getMedicineStock(page, size, true);
    }
}
