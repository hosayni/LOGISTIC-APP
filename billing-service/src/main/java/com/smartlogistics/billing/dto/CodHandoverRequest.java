package com.smartlogistics.billing.dto;

import jakarta.validation.constraints.NotBlank;

public record CodHandoverRequest(@NotBlank String trackingNumber, @NotBlank String fromAccount,
        @NotBlank String toAccount) {}
