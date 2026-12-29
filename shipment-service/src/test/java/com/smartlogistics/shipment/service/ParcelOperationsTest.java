package com.smartlogistics.shipment.service;

import com.smartlogistics.shipment.controller.ParcelOperations;
import com.smartlogistics.shipment.entity.*;
import com.smartlogistics.shipment.exception.BusinessRuleException;
import jakarta.persistence.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.stream.Stream;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static com.smartlogistics.shipment.entity.ShipmentStatus.*;

class ParcelOperationsTest {
    @Test void completeLoadRequiresAllParcelsAndCorrectRoute() {
        var em = mock(EntityManager.class);
        var service = mock(ShipmentService.class);
        var operations = new ParcelOperations(em, service);
        var a = Parcel.builder().id(1L).lastOperation("RECEIVE").build();
        var b = Parcel.builder().id(2L).lastOperation("RECEIVE").build();
        var shipment = Shipment.builder().id(3L).status(ASSIGNED).routePlanId(7L)
                .originHub("CASA").parcels(List.of(a,b)).build();
        TypedQuery<Long> query = mock(TypedQuery.class);
        when(em.createQuery(anyString(), eq(Long.class))).thenReturn(query);
        when(query.setParameter(eq("id"), anyLong())).thenReturn(query);
        when(query.getResultStream()).thenAnswer(call -> Stream.of(3L));
        when(em.find(Shipment.class,3L,LockModeType.PESSIMISTIC_WRITE)).thenReturn(shipment);
        when(em.find(Parcel.class,1L)).thenReturn(a);
        when(em.find(Parcel.class,2L)).thenReturn(b);
        assertThrows(BusinessRuleException.class, () -> operations.scan(load(1,8),4L,"ADMIN"));
        operations.scan(load(1,7),4L,"ADMIN");
        assertThrows(BusinessRuleException.class, () -> operations.scan(load(1,7),4L,"ADMIN"));
        verifyNoInteractions(service);
        operations.scan(load(2,7),4L,"ADMIN");
        verify(service).updateStatus(3L, PICKED_UP);
        verify(service).updateStatus(3L, IN_TRANSIT);
    }

    @Test void rescueRequiresEveryRemainingParcelAndPreservesDeliveryProgress() {
        var em = mock(EntityManager.class);
        var operations = new ParcelOperations(em, mock(ShipmentService.class));
        var parcel = Parcel.builder().id(1L).lastOperation("LOAD").build();
        var shipment = Shipment.builder().id(3L).driverUserId(4L).status(IN_TRANSIT)
                .routePlanId(7L).parcels(List.of(parcel)).build();
        when(em.find(Shipment.class,3L,LockModeType.PESSIMISTIC_WRITE)).thenReturn(shipment);
        var request = new ParcelOperations.Rescue(7L, 4L, 8L, List.of(3L));
        assertThrows(BusinessRuleException.class, () -> operations.rescue(request));
        parcel.setRescueScanDriver(4L);
        operations.rescue(request);
        operations.rescue(request);
        assertEquals(8L, shipment.getDriverUserId());
        assertEquals("LOAD", parcel.getLastOperation());
        assertNull(parcel.getRescueScanDriver());
    }

    @Test void refusedAndMissingCannotEnterNormalDispatch() {
        var em = mock(EntityManager.class);
        var operations = new ParcelOperations(em, mock(ShipmentService.class));
        var parcel = Parcel.builder().id(1L).anomaly("MISSING").build();
        var shipment = Shipment.builder().id(3L).status(RETURN_IN_PROGRESS).parcels(List.of(parcel)).build();
        when(em.find(Shipment.class,3L,LockModeType.PESSIMISTIC_WRITE)).thenReturn(shipment);
        var manifest = new ParcelOperations.Manifest(7L, 4L, List.of(3L), "CASA", null);
        assertThrows(BusinessRuleException.class, () -> operations.reserve(manifest));
        shipment.setStatus(AT_HUB);
        assertThrows(BusinessRuleException.class, () -> operations.reserve(manifest));
    }

    private ParcelOperations.Scan load(long parcel, long route) {
        return new ParcelOperations.Scan(UUID.randomUUID(), "SLP:1:PCL-"+parcel, "LOAD", "CASA", route);
    }
}
