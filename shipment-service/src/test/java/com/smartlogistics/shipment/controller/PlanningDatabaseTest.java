package com.smartlogistics.shipment.controller;

import com.smartlogistics.shipment.entity.*;
import com.smartlogistics.shipment.exception.BusinessRuleException;
import com.smartlogistics.shipment.mapper.ShipmentMapper;
import com.smartlogistics.shipment.service.ShipmentService;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static com.smartlogistics.shipment.entity.ShipmentStatus.*;

@DataJpaTest(properties = {"spring.cloud.config.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect"}, showSql=false)
class PlanningDatabaseTest {
    @Autowired EntityManager em;
    private final LocalDate day = LocalDate.now();

    private Shipment shipment(ShipmentStatus status) {
        var s = Shipment.builder().trackingCode("TEST-" + status).clientId(8L).status(status)
                .priority(Priority.STANDARD).paymentMode(PaymentMode.PREPAID).paymentStatus(PaymentStatus.PAID)
                .originAddress("A").destinationAddress("B")
                .estimatedDelivery(day.minusDays(1)).build();
        s.getParcels().add(Parcel.builder().shipment(s).weightKg(3d).volumeM3(0.5d).currentHub("CASA").build());
        em.persist(s);
        return s;
    }

    @Test void reviewDoesNotBypassTheDateOrThePhysicalReturn() {
        var s = shipment(FAILED);
        s.setRoutePlanId(7L);
        s.setReviewReason("INVALID_ADDRESS");
        s.setDeliveryLat(12d);
        var service = mock(ShipmentService.class);
        var planning = new PlanningController(em, new ShipmentMapper(), service);
        assertThrows(ResponseStatusException.class, () -> planning.candidates("DRIVER"));
        assertEquals("Adresse à corriger", planning.candidates("ADMIN").get(0).blocked());
        assertThrows(BusinessRuleException.class, () -> planning.review("ADMIN", s.getId(),
                new PlanningController.Review("B", day, false, false)));
        planning.review("ADMIN", s.getId(), new PlanningController.Review("C", day.plusDays(1), false, false));
        assertNull(s.getDeliveryLat());
        assertNotNull(planning.candidates("ADMIN").get(0).blocked());
        var manifest = new ParcelOperations.Manifest(9L, 6L, java.util.List.of(s.getId()), "CASA", null);
        var ops = new ParcelOperations(em, service);
        assertThrows(BusinessRuleException.class, () -> ops.reserve(manifest));
        s.setRetryOn(day);
        assertThrows(BusinessRuleException.class, () -> ops.reserve(manifest));
        s.getParcels().get(0).setLastOperation("RECEIVE");
        assertNull(planning.candidates("ADMIN").get(0).blocked());
        ops.reserve(manifest);
        verify(service).updateStatus(s.getId(), ASSIGNED);
        assertEquals("RECEIVE", s.getParcels().get(0).getLastOperation());
    }

    @Test void aggregatesDistinctActivityByEventDay() {
        var s = shipment(DELIVERED);
        for (var status : java.util.List.of(DELAYED, FAILED, DELIVERED)) {
            em.persist(ShipmentStatusHistory.builder().shipmentId(s.getId()).newStatus(status)
                    .occurredAt(day.atTime(12, 0)).build());
        }
        var stats = new DeliveryMetricsController(em);
        assertEquals(new DeliveryMetricsController.Metrics(1,1,1,0,1,1), stats.day(day));
        assertEquals(0, stats.day(day.plusDays(1)).total());
    }
}
