package com.kdei.hmsb.Controller;

import com.kdei.hmsb.dto.DispenseRequest;
import com.kdei.hmsb.dto.StockUpdateRequest;
import com.kdei.hmsb.model.MedicineStock;
import com.kdei.hmsb.model.Prescription;
import com.kdei.hmsb.service.HospitalService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/pharmacy")
public class PharmacyController {
    private final HospitalService hospitalService;

    public PharmacyController(HospitalService hospitalService) {
        this.hospitalService = hospitalService;
    }

    @PreAuthorize("hasRole('PHARMACIST')")
    @PostMapping("/dispense")
    public ResponseEntity<Prescription> dispense(@Valid @RequestBody DispenseRequest req) {
        Prescription p = hospitalService.dispenseMedicine(req.getPrescriptionId());
        return ResponseEntity.ok(p);
    }

    @PreAuthorize("hasRole('PHARMACIST')")
    @PutMapping("/stock")
    public ResponseEntity<MedicineStock> updateStock(@Valid @RequestBody StockUpdateRequest req) {
        return ResponseEntity.ok(hospitalService.updateMedicineStock(req));
    }

    @PreAuthorize("hasRole('PHARMACIST')")
    @GetMapping("/prescriptions")
    public ResponseEntity<List<Prescription>> prescriptionsToDispense(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return ResponseEntity.ok(hospitalService.getPrescriptionsToDispense(page, size));
    }

    @PreAuthorize("hasRole('PHARMACIST')")
    @GetMapping("/stock")
    public List<MedicineStock> stock(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
        return hospitalService.getMedicineStock(page, size, false);
    }
}
