package com.smartlogistics.driver.client;

import com.smartlogistics.driver.dto.ShipmentDto;
import com.smartlogistics.driver.dto.ShipmentStatusUpdateRequest;
import com.smartlogistics.driver.exception.RemoteServiceUnavailableException;
import com.smartlogistics.driver.exception.ResourceNotFoundException;
import feign.FeignException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ShipmentIntegrationService {

    private final ShipmentFeignClient shipmentFeignClient;

    public String recipient(Long id) { return shipmentFeignClient.recipient(id); }

    @CircuitBreaker(name = "shipmentService", fallbackMethod = "releaseAssignmentFallback")
    @Retry(name = "shipmentService")
    public String releaseAssignment(Long shipmentId) {
        try {
            return shipmentFeignClient.releaseAssignment(shipmentId);
        } catch (FeignException.NotFound ex) {
            log.warn("Expédition #{} introuvable lors de la libération d'affectation", shipmentId);
            return null;
        } catch (FeignException.BadRequest | FeignException.Conflict ex) {
            throw new com.smartlogistics.driver.exception.BusinessRuleException(
                    "Signalez un incident ou un transfert");
        }
    }

    public String releaseAssignmentFallback(Long shipmentId, Throwable cause) {
        if (cause instanceof com.smartlogistics.driver.exception.BusinessRuleException bre) {
            throw bre;
        }
        log.warn("Fallback Resilience4j [shipmentService#releaseAssignment] pour shipmentId={} : {}",
                shipmentId, cause.getMessage());
        return null;
    }

    @CircuitBreaker(name = "shipmentService", fallbackMethod = "getShipmentByIdFallback")
    @Retry(name = "shipmentService")
    public ShipmentDto getShipmentById(Long shipmentId) {
        try {
            return shipmentFeignClient.getShipmentById(shipmentId);
        } catch (FeignException.NotFound ex) {
            throw new ResourceNotFoundException("Expédition introuvable avec l'id : " + shipmentId);
        }
    }

    @CircuitBreaker(name = "shipmentService", fallbackMethod = "assignShipmentFallback")
    @Retry(name = "shipmentService")
    public ShipmentDto assignShipment(Long shipmentId) {
        try {
            return shipmentFeignClient.updateShipmentStatus(shipmentId, new ShipmentStatusUpdateRequest("ASSIGNED"));
        } catch (FeignException.NotFound ex) {
            throw new ResourceNotFoundException("Expédition introuvable avec l'id : " + shipmentId);
        }
    }

    @CircuitBreaker(name = "shipmentService", fallbackMethod = "updateShipmentStatusFallback")
    @Retry(name = "shipmentService")
    public ShipmentDto updateShipmentStatus(Long shipmentId, String status) {
        try {
            return shipmentFeignClient.updateShipmentStatus(shipmentId, new ShipmentStatusUpdateRequest(status));
        } catch (FeignException.NotFound ex) {
            log.warn("Expédition #{} introuvable lors de la synchronisation du statut {}", shipmentId, status);
            return null;
        }
    }

    public ShipmentDto recordFailure(Long id, String reason, java.time.LocalDate retryOn) {
        return shipmentFeignClient.updateShipmentStatus(id,
                new ShipmentStatusUpdateRequest("FAILED", reason, retryOn));
    }

    public ShipmentDto updateShipmentStatusFallback(Long shipmentId, String status, Throwable cause) {
        log.warn("Fallback Resilience4j [shipmentService#updateShipmentStatus] pour shipmentId={} -> {} : {}",
                shipmentId, status, cause.getMessage());
        return null;
    }

    public ShipmentDto getShipmentByIdFallback(Long shipmentId, Throwable cause) {
        if (cause instanceof ResourceNotFoundException notFound) {
            throw notFound;
        }
        log.error("Fallback Resilience4j [shipmentService#getShipmentById] pour shipmentId={} : {}",
                shipmentId, cause.getMessage());
        throw new RemoteServiceUnavailableException(
                "Le service expéditions (shipment-service) est temporairement indisponible. Impossible de consulter l'expédition #"
                        + shipmentId + ".",
                cause
        );
    }

    public ShipmentDto assignShipmentFallback(Long shipmentId, Throwable cause) {
        if (cause instanceof ResourceNotFoundException notFound) {
            throw notFound;
        }
        log.error("Fallback Resilience4j [shipmentService#assignShipment] pour shipmentId={} : {}",
                shipmentId, cause.getMessage());
        throw new RemoteServiceUnavailableException(
                "Le service expéditions (shipment-service) est temporairement indisponible. Impossible de passer l'expédition #"
                        + shipmentId + " au statut ASSIGNED.",
                cause
        );
    }
}
