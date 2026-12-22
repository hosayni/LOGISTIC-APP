package com.smartlogistics.driver.client;

import com.smartlogistics.driver.exception.RemoteServiceUnavailableException;
import com.smartlogistics.driver.exception.ResourceNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.net.ConnectException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(MockitoExtension.class)
class VehicleIntegrationServiceFallbackTest {

    @Mock
    private VehicleFeignClient vehicleFeignClient;

    @InjectMocks
    private VehicleIntegrationService vehicleIntegrationService;

    @Test
    void getVehicleByIdFallback_shouldThrowClearServiceUnavailableError() {
        ConnectException outage = new ConnectException("Connection refused: vehicle-service");

        assertThatThrownBy(() -> vehicleIntegrationService.getVehicleByIdFallback(42L, outage))
                .isInstanceOf(RemoteServiceUnavailableException.class)
                .hasMessageContaining("vehicle-service")
                .hasMessageContaining("#42")
                .hasMessageContaining("temporairement indisponible");
    }

    @Test
    void getAvailableVehiclesFallback_shouldThrowClearServiceUnavailableError() {
        RuntimeException timeout = new RuntimeException("Read timed out");

        assertThatThrownBy(() -> vehicleIntegrationService.getAvailableVehiclesFallback(timeout))
                .isInstanceOf(RemoteServiceUnavailableException.class)
                .hasMessageContaining("vehicle-service")
                .hasMessageContaining("véhicules disponibles");
    }

    @Test
    void updateVehicleStatusFallback_shouldThrowClearServiceUnavailableError() {
        RuntimeException circuitOpen = new RuntimeException("CircuitBreaker 'vehicleService' is OPEN");

        assertThatThrownBy(() -> vehicleIntegrationService.updateVehicleStatusFallback(7L, "IN_USE", circuitOpen))
                .isInstanceOf(RemoteServiceUnavailableException.class)
                .hasMessageContaining("#7")
                .hasMessageContaining("IN_USE");
    }

    @Test
    void getVehicleByIdFallback_shouldRethrowResourceNotFoundAsIs() {
        ResourceNotFoundException notFound = new ResourceNotFoundException("Véhicule introuvable avec l'id : 99");

        assertThatThrownBy(() -> vehicleIntegrationService.getVehicleByIdFallback(99L, notFound))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("99");
    }
}
