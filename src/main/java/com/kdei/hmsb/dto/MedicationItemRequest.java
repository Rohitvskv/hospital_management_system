package com.kdei.hmsb.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record MedicationItemRequest(@NotNull @Positive Long medicineStockId,
                                    @Positive int quantity,
                                    @Size(max = 255) String dosage) {}
