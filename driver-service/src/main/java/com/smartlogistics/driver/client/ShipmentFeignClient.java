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

    record Manifest(Long routePlanId, Long driverUserId, java.util.List<Long> shipmentIds, String originHub, String destinationHub) {}

    @org.springframework.web.bind.annotation.PostMapping("/internal/manifest")
    void reserve(@RequestBody Manifest manifest);

    @GetMapping("/{id}")
    ShipmentDto getShipmentById(@PathVariable("id") Long id);

    @PatchMapping("/{id}/status")
    ShipmentDto updateShipmentStatus(
            @PathVariable("id") Long id,
            @RequestBody ShipmentStatusUpdateRequest request
    );
}
