package com.smartlogistics.gateway.exception;

import com.smartlogistics.gateway.dto.GatewayErrorResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.support.WebExchangeBindException;
import org.springframework.web.server.ServerWebInputException;

import java.util.stream.Collectors;

@RestControllerAdvice
public class GatewayExceptionHandler {

    @ExceptionHandler(WebExchangeBindException.class)
    public ResponseEntity<GatewayErrorResponse> handleValidationErrors(WebExchangeBindException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(GatewayErrorResponse.of(HttpStatus.BAD_REQUEST.value(), "Bad Request", message));
    }

    @ExceptionHandler(ServerWebInputException.class)
    public ResponseEntity<GatewayErrorResponse> handleMalformedInput(ServerWebInputException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(GatewayErrorResponse.of(
                        HttpStatus.BAD_REQUEST.value(),
                        "Bad Request",
                        "Requête invalide ou corps JSON malformé"
                ));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<GatewayErrorResponse> handleIllegalState(IllegalStateException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(GatewayErrorResponse.of(HttpStatus.CONFLICT.value(), "Conflict", ex.getMessage()));
    }
}
