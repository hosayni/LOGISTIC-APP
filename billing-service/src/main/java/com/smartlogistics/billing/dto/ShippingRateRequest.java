package com.smartlogistics.billing.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

public record ShippingRateRequest(String originZoneCode, String destZoneCode,
        BigDecimal actualWeightKg, BigDecimal lengthCm, BigDecimal widthCm, BigDecimal heightCm,
        LocalDate shipmentDate, Map<String, BigDecimal> accessorialFees) {}
