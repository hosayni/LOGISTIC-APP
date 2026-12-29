package com.smartlogistics.shipment.controller;

import com.smartlogistics.shipment.entity.ShipmentStatus;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;

@RestController
@RequiredArgsConstructor
public class DeliveryMetricsController {
    private final EntityManager em;

    public record Metrics(int total, int delivered, int delayed, int onTime, int datedDeliveries, int failed) {}

    @Transactional(readOnly=true)
    @GetMapping("/api/shipments/internal/metrics/{day}")
    public Metrics day(@PathVariable LocalDate day) {
        // Count each shipment once per indicator, even after several attempts on the same day.
        Object[] row = em.createQuery("""
                select count(distinct s.id),
                       count(distinct case when h.newStatus=:done then s.id end),
                       count(distinct case when h.newStatus=:late or
                           (h.newStatus=:done and s.estimatedDelivery < :day) then s.id end),
                       count(distinct case when h.newStatus=:done and s.estimatedDelivery >= :day then s.id end),
                       count(distinct case when h.newStatus=:done and s.estimatedDelivery is not null then s.id end),
                       count(distinct case when h.newStatus=:failed or
                           (h.newStatus=:returning and h.previousStatus=:out) then s.id end)
                from ShipmentStatusHistory h join Shipment s on h.shipmentId=s.id
                where h.occurredAt>=:start and h.occurredAt<:finish
                """, Object[].class)
                .setParameter("start", day.atStartOfDay()).setParameter("finish", day.plusDays(1).atStartOfDay())
                .setParameter("day", day).setParameter("done", ShipmentStatus.DELIVERED)
                .setParameter("late", ShipmentStatus.DELAYED).setParameter("failed", ShipmentStatus.FAILED)
                .setParameter("out", ShipmentStatus.OUT_FOR_DELIVERY).setParameter("returning", ShipmentStatus.RETURN_IN_PROGRESS)
                .getSingleResult();
        return new Metrics(((Number) row[0]).intValue(), ((Number) row[1]).intValue(),
                ((Number) row[2]).intValue(), ((Number) row[3]).intValue(),
                ((Number) row[4]).intValue(), ((Number) row[5]).intValue());
    }
}
