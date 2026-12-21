package com.kdei.hmsb.Controller;

import com.kdei.hmsb.model.LabTest;
import com.kdei.hmsb.service.HospitalService;
import com.kdei.hmsb.dto.LabResultRequest;
import com.kdei.hmsb.dto.LabStatusRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.Authentication;
import java.util.List;

@RestController
@RequestMapping("/api/lab")
public class LabController {
    private final HospitalService hospitalService;

    public LabController(HospitalService hospitalService) {
        this.hospitalService = hospitalService;
    }

    @PreAuthorize("hasRole('LABTECHNICIAN')")
    @PostMapping("/results")
    public ResponseEntity<LabTest> addResult(@Valid @RequestBody LabResultRequest body,Authentication auth) {
        LabTest t = hospitalService.addLabResult(body.testRequestId(), body.result());
        return ResponseEntity.ok(t);
    }

    @PreAuthorize("hasRole('LABTECHNICIAN')")
    @PutMapping("/tests/{testId}")
    public ResponseEntity<LabTest> updateStatus(@PathVariable Long testId, @Valid @RequestBody LabStatusRequest body,Authentication auth) {
        LabTest t = hospitalService.updateLabTestStatus(testId, body.status());
        return ResponseEntity.ok(t);
    }

    @PreAuthorize("hasRole('LABTECHNICIAN')")
    @GetMapping("/tests/pending")
    public ResponseEntity<List<LabTest>> pendingTests(Authentication auth, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return ResponseEntity.ok(hospitalService.getPendingLabTests(page, size));
    }
}
