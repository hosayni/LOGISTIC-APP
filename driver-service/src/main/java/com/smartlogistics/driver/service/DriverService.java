package com.smartlogistics.driver.service;

import com.smartlogistics.driver.dto.DriverRequest;
import com.smartlogistics.driver.dto.DriverResponse;
import com.smartlogistics.driver.dto.HosRemainingResponse;
import com.smartlogistics.driver.entity.DriverStatus;

import java.util.List;

public interface DriverService {

    DriverResponse createDriver(DriverRequest request);

    List<DriverResponse> getAllDrivers();

    DriverResponse getDriverById(Long id);

    DriverResponse getDriverByEmail(String email);

    DriverResponse getDriverByUserId(Long userId);

    List<DriverResponse> getAvailableDrivers();

    DriverResponse updateDriver(Long id, DriverRequest request);

    DriverResponse updateDriverStatus(Long id, DriverStatus status);

    void deleteDriver(Long id);

    HosRemainingResponse getHosRemaining(Long id);
}
