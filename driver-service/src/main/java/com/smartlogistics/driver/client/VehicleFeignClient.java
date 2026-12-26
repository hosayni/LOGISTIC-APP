package com.smartlogistics.driver.client;

import com.smartlogistics.driver.dto.VehicleComplianceDto;
import com.smartlogistics.driver.dto.VehicleDto;
import com.smartlogistics.driver.dto.VehicleStatusUpdateRequest;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;

@FeignClient(name = "vehicle-service", path = "/api/vehicles")
public interface VehicleFeignClient {

    @GetMapping("/{id}")
    VehicleDto getVehicleById(@PathVariable("id") Long id);

    @GetMapping("/{id}/compliance-status")
    VehicleComplianceDto getVehicleComplianceStatus(@PathVariable("id") Long id);

    @GetMapping("/available")
    List<VehicleDto> getAvailableVehicles();

    @PatchMapping("/{id}/status")
    VehicleDto updateVehicleStatus(
            @PathVariable("id") Long id,
            @RequestBody VehicleStatusUpdateRequest request
    );
}
