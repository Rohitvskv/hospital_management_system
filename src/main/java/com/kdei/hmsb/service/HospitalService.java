package com.kdei.hmsb.service;

import com.kdei.hmsb.dto.*;
import com.kdei.hmsb.model.Appointment;
import com.kdei.hmsb.model.LabTest;
import com.kdei.hmsb.model.MedicineStock;
import com.kdei.hmsb.model.Prescription;

import java.util.List;

public interface HospitalService {
    default List<Appointment> getDoctorAppointmentsByEmail(String email) { return getDoctorAppointmentsByEmail(email, 0, 50); }
    List<Appointment> getDoctorAppointmentsByEmail(String email, int page, int size);
    Prescription createOrUpdatePrescription(PrescriptionRequest req, String doctorEmail);
    LabTest requestLabTest(LabTestRequest req, String doctorEmail);
    default List<Appointment> getPatientHistory(Long id, String email) { return getPatientHistory(id, email, 0, 50); }
    List<Appointment> getPatientHistory(Long id, String email, int page, int size);

    // patient
    Appointment bookAppointment(String patientEmail, AppointmentBookingRequest req);
    default List<Appointment> getPatientAppointments(String email) { return getPatientAppointments(email, 0, 50); }
    List<Appointment> getPatientAppointments(String email, int page, int size);
    default List<Prescription> getPatientPrescriptions(String email) { return getPatientPrescriptions(email, 0, 50); }
    List<Prescription> getPatientPrescriptions(String email, int page, int size);
    default List<LabTest> getPatientLabResults(String email) { return getPatientLabResults(email, 0, 50); }
    List<LabTest> getPatientLabResults(String email, int page, int size);

    // receptionist
    com.kdei.hmsb.model.User registerPatientByReceptionist(ReceptionistPatientRequest req);
    Appointment bookAppointmentForPatientByReceptionist(Long patientId, AppointmentBookingRequest req);
    Appointment checkinAppointment(Long appointmentId, String status);

    // lab technician
    LabTest addLabResult(Long testRequestId, String result);
    LabTest updateLabTestStatus(Long testId, String status);
    default List<LabTest> getPendingLabTests() { return getPendingLabTests(0, 50); }
    List<LabTest> getPendingLabTests(int page, int size);

    // pharmacy
    Prescription dispenseMedicine(Long prescriptionId);
    MedicineStock updateMedicineStock(StockUpdateRequest req);
    default List<Prescription> getPrescriptionsToDispense() { return getPrescriptionsToDispense(0, 50); }
    List<Prescription> getPrescriptionsToDispense(int page, int size);
    List<MedicineStock> getMedicineStock(int page, int size, boolean availableOnly);
}
