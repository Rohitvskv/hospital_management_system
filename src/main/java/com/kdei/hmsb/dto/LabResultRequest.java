package com.kdei.hmsb.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record LabResultRequest(@NotNull @Positive Long testRequestId,
                               @NotBlank @Size(max = 4000) String result) {
}
