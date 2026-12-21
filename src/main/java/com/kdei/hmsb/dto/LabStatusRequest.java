package com.kdei.hmsb.dto;

import jakarta.validation.constraints.NotBlank;

public record LabStatusRequest(@NotBlank String status) {
}
