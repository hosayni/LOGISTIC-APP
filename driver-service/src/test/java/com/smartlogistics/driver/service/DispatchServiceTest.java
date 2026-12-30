package com.smartlogistics.driver.service;

import com.smartlogistics.driver.client.*;
import com.smartlogistics.driver.controller.DispatchController;
import com.smartlogistics.driver.dto.*;
import com.smartlogistics.driver.entity.*;
import com.smartlogistics.driver.exception.BusinessRuleException;
import com.smartlogistics.driver.repository.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DispatchServiceTest {
    private final VehicleDto truck = new VehicleDto(1L,"A","A","B","C","TRUCK",1000d,8d,"AVAILABLE");
    private final ShipmentDto first = new ShipmentDto(1L,"A","CREATED",700d,6.5);

    @Test void modeAndVehicleMustMatchEvenForManualDispatch() {
        DispatchService.checkMode("VAN", null);
        DispatchService.checkMode("TRUCK", "RABAT-01");
        assertThrows(BusinessRuleException.class, () -> DispatchService.checkMode("TRUCK", null));
        assertThrows(BusinessRuleException.class, () -> DispatchService.checkMode("VAN", "RABAT-01"));
    }

    @Test void cumulativeLimits() {
        var exact = new ShipmentDto(2L,"B","CREATED",300d,1.5);
        assertEquals(8d, DispatchService.capacity(truck, List.of(first, exact)).volumeM3());
        for (ShipmentDto invalid : List.of(new ShipmentDto(2L,"B","CREATED",100d,2d),
                new ShipmentDto(2L,"B","CREATED",301d,1d),
                new ShipmentDto(2L,"B","CREATED",null,1d)))
            assertThrows(BusinessRuleException.class, () -> DispatchService.capacity(truck, List.of(first, invalid)));
    }

    @Test void createBlocksUnpaidPrepaidShipment() {
        EntityManager em = mock(EntityManager.class);
        AssignmentServiceImpl eligibility = mock(AssignmentServiceImpl.class);
        AssignmentRepository assignments = mock(AssignmentRepository.class);
        VehicleIntegrationService vehicles = mock(VehicleIntegrationService.class);
        ShipmentFeignClient shipments = mock(ShipmentFeignClient.class);
        DeliveryAttemptRepository attempts = mock(DeliveryAttemptRepository.class);

        Driver driver = Driver.builder().id(1L).userId(3L).status(DriverStatus.AVAILABLE).build();
        when(em.find(Driver.class, 1L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(driver);
        when(eligibility.eligibleVehicle(driver, 1L)).thenReturn(truck);
        HubDirectory hubs = mock(HubDirectory.class);
        when(shipments.selected(List.of(50L))).thenReturn(List.of(
                new ShipmentFeignClient.Candidate(50L, "STANDARD", 10d, 0.2d, "CASA-01", null, null, null, "PREPAID", "UNPAID")));

        DispatchService service = new DispatchService(em, hubs, eligibility, assignments, vehicles, shipments, attempts);
        var req = new DispatchController.Request(1L, 1L, List.of(50L), "CASA-01", null, null);
        assertThrows(BusinessRuleException.class, () -> service.create(req));
        verify(em, never()).persist(any());
        verify(vehicles, never()).updateVehicleStatus(anyLong(), anyString());
    }

    @Test void createBlocksRefundedPrepaidShipmentUsingShippingFeeStatus() {
        EntityManager em = mock(EntityManager.class);
        AssignmentServiceImpl eligibility = mock(AssignmentServiceImpl.class);
        AssignmentRepository assignments = mock(AssignmentRepository.class);
        VehicleIntegrationService vehicles = mock(VehicleIntegrationService.class);
        ShipmentFeignClient shipments = mock(ShipmentFeignClient.class);
        DeliveryAttemptRepository attempts = mock(DeliveryAttemptRepository.class);

        Driver driver = Driver.builder().id(1L).userId(3L).status(DriverStatus.AVAILABLE).build();
        when(em.find(Driver.class, 1L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(driver);
        when(eligibility.eligibleVehicle(driver, 1L)).thenReturn(truck);
        HubDirectory hubs = mock(HubDirectory.class);
        when(shipments.selected(List.of(51L))).thenReturn(List.of(
                new ShipmentFeignClient.Candidate(51L, "STANDARD", 10d, 0.2d, "CASA-01", null, null, null,
                        "PREPAID", "REFUNDED", "REFUNDED", "NOT_APPLICABLE")));

        DispatchService service = new DispatchService(em, hubs, eligibility, assignments, vehicles, shipments, attempts);
        var req = new DispatchController.Request(1L, 1L, List.of(51L), "CASA-01", null, null);
        assertThrows(BusinessRuleException.class, () -> service.create(req));
        verify(em, never()).persist(any());
    }

    @Test void createAllowsFeeExemptPrepaidReturnShipment() {
        EntityManager em = mock(EntityManager.class);
        AssignmentServiceImpl eligibility = mock(AssignmentServiceImpl.class);
        AssignmentRepository assignments = mock(AssignmentRepository.class);
        VehicleIntegrationService vehicles = mock(VehicleIntegrationService.class);
        ShipmentFeignClient shipments = mock(ShipmentFeignClient.class);
        DeliveryAttemptRepository attempts = mock(DeliveryAttemptRepository.class);

        Driver driver = Driver.builder().id(1L).userId(3L).status(DriverStatus.AVAILABLE).build();
        when(em.find(Driver.class, 1L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(driver);
        when(eligibility.eligibleVehicle(driver, 1L)).thenReturn(truck);
        HubDirectory hubs = mock(HubDirectory.class);
        when(shipments.selected(List.of(52L))).thenReturn(List.of(
                new ShipmentFeignClient.Candidate(52L, "STANDARD", 10d, 0.2d, "CASA-01", null, null, null,
                        "PREPAID", "UNPAID", "UNPAID", "NOT_APPLICABLE", true)));

        DispatchService service = new DispatchService(em, hubs, eligibility, assignments, vehicles, shipments, attempts);
        var req = new DispatchController.Request(1L, 1L, List.of(52L), "CASA-01", "RABAT-01", null);
        assertDoesNotThrow(() -> service.create(req));
        verify(shipments).reserve(any());
    }
}
