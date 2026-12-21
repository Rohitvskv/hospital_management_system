package com.kdei.hmsb.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.Valid;
import java.util.List;

public class PrescriptionRequest {
    @NotNull
    private Long appointmentId;

    @NotBlank
    @Size(max = 2000)
    private String diagnosis;

    @Size(max = 2000)
    private String medicine;

    @Valid
    @Size(max = 50)
    private List<MedicationItemRequest> items;

    public Long getAppointmentId() { return appointmentId; }
    public void setAppointmentId(Long appointmentId) { this.appointmentId = appointmentId; }
    public String getDiagnosis() { return diagnosis; }
    public void setDiagnosis(String diagnosis) { this.diagnosis = diagnosis; }
    public String getMedicine() { return medicine; }
    public void setMedicine(String medicine) { this.medicine = medicine; }
    public List<MedicationItemRequest> getItems() { return items; }
    public void setItems(List<MedicationItemRequest> items) { this.items = items; }
}
