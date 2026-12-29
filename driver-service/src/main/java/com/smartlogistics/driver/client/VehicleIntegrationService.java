package com.smartlogistics.driver.client;

import com.smartlogistics.driver.dto.VehicleComplianceDto;
import com.smartlogistics.driver.dto.VehicleDto;
import com.smartlogistics.driver.dto.VehicleStatusUpdateRequest;
import com.smartlogistics.driver.exception.RemoteServiceUnavailableException;
import com.smartlogistics.driver.exception.ResourceNotFoundException;
import feign.FeignException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class VehicleIntegrationService {

    private final VehicleFeignClient vehicleFeignClient;

    @CircuitBreaker(name = "vehicleService", fallbackMethod = "getVehicleByIdFallback")
    @Retry(name = "vehicleService")
    public VehicleDto getVehicleById(Long vehicleId) {
        try {
            return vehicleFeignClient.getVehicleById(vehicleId);
        } catch (FeignException.NotFound ex) {
            throw new ResourceNotFoundException("Véhicule introuvable avec l'id : " + vehicleId);
        }
    }

    @CircuitBreaker(name = "vehicleService", fallbackMethod = "getVehicleComplianceStatusFallback")
    @Retry(name = "vehicleService")
    public VehicleComplianceDto getVehicleComplianceStatus(Long vehicleId) {
        try {
            return vehicleFeignClient.getVehicleComplianceStatus(vehicleId);
        } catch (FeignException.NotFound ex) {
            return null;
        }
    }

    public VehicleComplianceDto getVehicleComplianceStatusFallback(Long vehicleId, Throwable cause) {
        if (cause instanceof ResourceNotFoundException) {
            return null;
        }
        log.error("Fallback Resilience4j [vehicleService#getVehicleComplianceStatus] pour vehicleId={} : {}",
                vehicleId, cause.getMessage());
        throw new RemoteServiceUnavailableException(
                "Le service véhicules (vehicle-service) est temporairement indisponible. "
                        + "Impossible de vérifier la conformité du véhicule #" + vehicleId + ".",
                cause
        );
    }

    @CircuitBreaker(name = "vehicleService", fallbackMethod = "getAvailableVehiclesFallback")
    @Retry(name = "vehicleService")
    public List<VehicleDto> getAvailableVehicles() {
        return vehicleFeignClient.getAvailableVehicles();
    }

    @CircuitBreaker(name = "vehicleService", fallbackMethod = "updateVehicleStatusFallback")
    @Retry(name = "vehicleService")
    public VehicleDto updateVehicleStatus(Long vehicleId, String status) {
        try {
            return vehicleFeignClient.updateVehicleStatus(vehicleId, new VehicleStatusUpdateRequest(status));
        } catch (FeignException.NotFound ex) {
            throw new ResourceNotFoundException("Véhicule introuvable avec l'id : " + vehicleId);
        }
    }

    public VehicleDto getVehicleByIdFallback(Long vehicleId, Throwable cause) {
        if (cause instanceof ResourceNotFoundException notFound) {
            throw notFound;
        }
        log.error("Fallback Resilience4j [vehicleService#getVehicleById] pour vehicleId={} : {}",
                vehicleId, cause.getMessage());
        throw new RemoteServiceUnavailableException(
                "Le service véhicules (vehicle-service) est temporairement indisponible. Impossible de vérifier le véhicule #"
                        + vehicleId + ". Veuillez réessayer ultérieurement.",
                cause
        );
    }

    public List<VehicleDto> getAvailableVehiclesFallback(Throwable cause) {
        log.error("Fallback Resilience4j [vehicleService#getAvailableVehicles] : {}", cause.getMessage());
        throw new RemoteServiceUnavailableException(
                "Le service véhicules (vehicle-service) est temporairement indisponible. Impossible de récupérer la liste des véhicules disponibles.",
                cause
        );
    }

    public VehicleDto updateVehicleStatusFallback(Long vehicleId, String status, Throwable cause) {
        if (cause instanceof ResourceNotFoundException notFound) {
            throw notFound;
        }
        log.error("Fallback Resilience4j [vehicleService#updateVehicleStatus] pour vehicleId={} -> {} : {}",
                vehicleId, status, cause.getMessage());
        throw new RemoteServiceUnavailableException(
                "Le service véhicules (vehicle-service) est temporairement indisponible. Impossible de mettre à jour le statut du véhicule #"
                        + vehicleId + " vers " + status + ".",
                cause
        );
    }
}
