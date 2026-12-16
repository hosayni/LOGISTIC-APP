package com.smartlogistics.gateway.dto;

import java.time.Instant;

public record GatewayErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String message
) {
    public static GatewayErrorResponse of(int status, String error, String message) {
        return new GatewayErrorResponse(Instant.now(), status, error, message);
    }
}
