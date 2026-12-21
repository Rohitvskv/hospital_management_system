package com.kdei.hmsb.model;

import jakarta.persistence.*;

@Embeddable
public class PrescriptionItem {
    @ManyToOne(optional = false)
    @JoinColumn(name = "medicine_stock_id")
    private MedicineStock medicineStock;
    @Column(nullable = false)
    private int quantity;
    private String dosage;

    public PrescriptionItem() {}
    public PrescriptionItem(MedicineStock medicineStock, int quantity, String dosage) {
        this.medicineStock = medicineStock;
        this.quantity = quantity;
        this.dosage = dosage;
    }
    public MedicineStock getMedicineStock() { return medicineStock; }
    public int getQuantity() { return quantity; }
    public String getDosage() { return dosage; }
}
