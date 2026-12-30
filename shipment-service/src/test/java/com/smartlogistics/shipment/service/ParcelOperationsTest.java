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

    @Test void releaseAssignmentReturnsCreatedWhenUnscannedAndAtHubWhenScanned() {
        var em = mock(EntityManager.class);
        var service = mock(ShipmentService.class);
        var operations = new ParcelOperations(em, service);

        var unscanned = Parcel.builder().id(10L).lastOperation(null).currentHub(null).build();
        var sUnscanned = Shipment.builder().id(30L).status(ASSIGNED).routePlanId(7L)
                .driverUserId(4L).originHub("CASA-01").parcels(List.of(unscanned)).build();
        when(em.find(Shipment.class, 30L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(sUnscanned);

        assertEquals("CREATED", operations.releaseAssignment(30L));
        assertNull(sUnscanned.getDriverUserId());
        assertNull(sUnscanned.getRoutePlanId());
        assertNull(sUnscanned.getOriginHub());
        verify(service).updateStatus(30L, CREATED);

        var scanned = Parcel.builder().id(11L).lastOperation("RECEIVE").currentHub("CASA-01").build();
        var sScanned = Shipment.builder().id(31L).status(ASSIGNED).routePlanId(8L)
                .driverUserId(4L).originHub("CASA-01").parcels(List.of(scanned)).build();
        when(em.find(Shipment.class, 31L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(sScanned);

        assertEquals("AT_HUB", operations.releaseAssignment(31L));
        verify(service).updateStatus(31L, AT_HUB);

        var inTransit = Shipment.builder().id(32L).status(IN_TRANSIT).routePlanId(9L)
                .driverUserId(4L).originHub("CASA-01").parcels(List.of(scanned)).build();
        when(em.find(Shipment.class, 32L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(inTransit);
        assertThrows(BusinessRuleException.class, () -> operations.releaseAssignment(32L));
        assertEquals(9L, inTransit.getRoutePlanId());
        assertEquals(4L, inTransit.getDriverUserId());
        assertEquals("CASA-01", inTransit.getOriginHub());
        verify(service, never()).updateStatus(eq(32L), any());
    }

    @Test void reserveBlocksUnpaidPrepaidShipmentAndAllowsPaidPrepaid() {
        var em = mock(EntityManager.class);
        var service = mock(ShipmentService.class);
        var operations = new ParcelOperations(em, service);
        var parcel = Parcel.builder().id(5L).weightKg(2d).volumeM3(0.5d).build();
        var unpaid = Shipment.builder().id(50L).status(CREATED).paymentMode(PaymentMode.PREPAID)
                .paymentStatus(PaymentStatus.UNPAID).parcels(List.of(parcel)).build();
        when(em.find(Shipment.class, 50L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(unpaid);

        var manifest = new ParcelOperations.Manifest(1L, 4L, List.of(50L), "CASA-01", null);
        assertThrows(BusinessRuleException.class, () -> operations.reserve(manifest));
        verify(service, never()).updateStatus(anyLong(), any());

        unpaid.setPaymentStatus(PaymentStatus.PAID);
        operations.reserve(manifest);
        verify(service).updateStatus(50L, ASSIGNED);

        var exemptParcel = Parcel.builder().id(6L).weightKg(1d).volumeM3(0.2d).build();
        var exempt = Shipment.builder().id(51L).status(CREATED).paymentMode(PaymentMode.PREPAID)
                .paymentStatus(PaymentStatus.UNPAID).shippingFeeStatus(PaymentStatus.UNPAID)
                .feeExempt(true).parcels(List.of(exemptParcel)).build();
        when(em.find(Shipment.class, 51L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(exempt);
        operations.reserve(new ParcelOperations.Manifest(2L, 4L, List.of(51L), "CASA-01", null));
        verify(service).updateStatus(51L, ASSIGNED);
    }

    private ParcelOperations.Scan load(long parcel, long route) {
        return new ParcelOperations.Scan(UUID.randomUUID(), "SLP:1:PCL-"+parcel, "LOAD", "CASA", route);
    }

    @Test void allowsDamagedOnCreatedAndAdminDirectReturnWithoutRoute() {
        var em = mock(EntityManager.class);
        var service = mock(ShipmentService.class);
        var ops = new ParcelOperations(em, service);

        var parcel = Parcel.builder().id(80L).weightKg(1d).volumeM3(0.1d).build();
        var created = Shipment.builder().id(80L).status(CREATED).parcels(List.of(parcel)).build();
        var query = mock(jakarta.persistence.TypedQuery.class);
        when(em.createQuery("select p.shipment.id from Parcel p where p.id=:id", Long.class)).thenReturn(query);
        when(query.setParameter("id", 80L)).thenReturn(query);
        when(query.getResultStream()).thenAnswer(inv -> java.util.stream.Stream.of(80L));
        when(em.find(Shipment.class, 80L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(created);
        when(em.find(Parcel.class, 80L)).thenReturn(parcel);

        ops.scan(new ParcelOperations.Scan(UUID.randomUUID(), "PCL-80", "DAMAGED", "CASA-01", null), 1L, "ADMIN");
        assertEquals("DAMAGED", parcel.getAnomaly());

        var retParcel = Parcel.builder().id(81L).weightKg(1d).volumeM3(0.1d).build();
        var retShipment = Shipment.builder().id(81L).status(RETURN_IN_PROGRESS).routePlanId(null).parcels(List.of(retParcel)).build();
        when(query.setParameter("id", 81L)).thenReturn(query);
        when(query.getResultStream()).thenAnswer(inv -> java.util.stream.Stream.of(81L));
        when(em.find(Shipment.class, 81L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(retShipment);
        when(em.find(Parcel.class, 81L)).thenReturn(retParcel);

        ops.scan(new ParcelOperations.Scan(UUID.randomUUID(), "PCL-81", "RETURN_RECEIVE", "CASA-01", null), 1L, "ADMIN");
        assertEquals("RETURN_RECEIVE", retParcel.getLastOperation());
    }
}
