package com.smartlogistics.driver.client;

import com.smartlogistics.driver.dto.ShipmentDto;
import com.smartlogistics.driver.dto.ShipmentStatusUpdateRequest;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "shipment-service", path = "/api/shipments")
public interface ShipmentFeignClient {

    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
    record Candidate(Long id, String priority, Double totalWeightKg, Double totalVolumeM3,
                     String hub, String blocked, Double deliveryLat, Double deliveryLng,
                     String paymentMode, String paymentStatus, String shippingFeeStatus, String codStatus,
                     Boolean feeExempt) {
        public Candidate(Long id, String priority, Double totalWeightKg, Double totalVolumeM3,
                         String hub, String blocked, Double deliveryLat, Double deliveryLng) {
            this(id, priority, totalWeightKg, totalVolumeM3, hub, blocked, deliveryLat, deliveryLng,
                    "PREPAID", "PAID", "PAID", "NOT_APPLICABLE", false);
        }

        public Candidate(Long id, String priority, Double totalWeightKg, Double totalVolumeM3,
                         String hub, String blocked, Double deliveryLat, Double deliveryLng,
                         String paymentMode, String paymentStatus) {
            this(id, priority, totalWeightKg, totalVolumeM3, hub, blocked, deliveryLat, deliveryLng,
                    paymentMode, paymentStatus,
                    "COD".equalsIgnoreCase(paymentMode) ? "UNPAID" : paymentStatus,
                    "COD".equalsIgnoreCase(paymentMode) ? paymentStatus : "NOT_APPLICABLE", false);
        }

        public Candidate(Long id, String priority, Double totalWeightKg, Double totalVolumeM3,
                         String hub, String blocked, Double deliveryLat, Double deliveryLng,
                         String paymentMode, String paymentStatus, String shippingFeeStatus, String codStatus) {
            this(id, priority, totalWeightKg, totalVolumeM3, hub, blocked, deliveryLat, deliveryLng,
                    paymentMode, paymentStatus, shippingFeeStatus, codStatus, false);
        }
    }

    @org.springframework.web.bind.annotation.PostMapping("/internal/planning")
    java.util.List<Candidate> selected(@RequestBody java.util.List<Long> ids);

    record Rescue(Long planId, Long previousUser, Long nextUser, java.util.List<Long> shipments) {}

    @org.springframework.web.bind.annotation.PostMapping("/internal/rescue")
    void rescue(@RequestBody Rescue rescue);

    record Manifest(Long routePlanId, Long driverUserId, java.util.List<Long> shipmentIds, String originHub, String destinationHub) {}

    @org.springframework.web.bind.annotation.PostMapping("/internal/manifest")
    void reserve(@RequestBody Manifest manifest);

    @GetMapping("/internal/{id}/recipient")
    String recipient(@PathVariable("id") Long id);

    @org.springframework.web.bind.annotation.PostMapping("/internal/{id}/release-assignment")
    String releaseAssignment(@PathVariable("id") Long id);

    @GetMapping("/{id}")
    ShipmentDto getShipmentById(@PathVariable("id") Long id);

    @PatchMapping("/{id}/status")
    ShipmentDto updateShipmentStatus(
            @PathVariable("id") Long id,
            @RequestBody ShipmentStatusUpdateRequest request
    );
}
