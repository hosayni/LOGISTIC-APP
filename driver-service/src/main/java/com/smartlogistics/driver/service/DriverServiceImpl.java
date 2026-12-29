package com.smartlogistics.driver.service;

import com.smartlogistics.driver.dto.DriverRequest;
import com.smartlogistics.driver.dto.DriverResponse;
import com.smartlogistics.driver.dto.HosRemainingResponse;
import com.smartlogistics.driver.entity.Driver;
import com.smartlogistics.driver.entity.DriverStatus;
import com.smartlogistics.driver.exception.DuplicateResourceException;
import com.smartlogistics.driver.exception.ResourceNotFoundException;
import com.smartlogistics.driver.mapper.DriverMapper;
import com.smartlogistics.driver.repository.DriverRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DriverServiceImpl implements DriverService {

    private final DriverRepository driverRepository;
    private final DriverMapper driverMapper;

    @Override
    @Transactional
    public DriverResponse createDriver(DriverRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        String normalizedLicense = request.licenseNumber().trim().toUpperCase();

        if (driverRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new DuplicateResourceException("Un chauffeur avec l'email '" + normalizedEmail + "' existe déjà");
        }
        if (driverRepository.existsByLicenseNumberIgnoreCase(normalizedLicense)) {
            throw new DuplicateResourceException("Un chauffeur avec le numéro de permis '" + normalizedLicense + "' existe déjà");
        }

        Driver driver = driverMapper.toEntity(request);
        return driverMapper.toResponse(driverRepository.save(driver));
    }

    @Override
    public List<DriverResponse> getAllDrivers() {
        return driverRepository.findAll().stream()
                .map(driverMapper::toResponse)
                .toList();
    }

    @Override
    public DriverResponse getDriverById(Long id) {
        return driverMapper.toResponse(findDriverOrThrow(id));
    }

    @Override
    public DriverResponse getDriverByEmail(String email) {
        Driver driver = driverRepository.findByEmailIgnoreCase(email.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Chauffeur introuvable avec l'email : " + email));
        return driverMapper.toResponse(driver);
    }

    @Override
    public List<DriverResponse> getAvailableDrivers() {
        return driverRepository.findByStatus(DriverStatus.AVAILABLE).stream()
                .map(driverMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public DriverResponse updateDriver(Long id, DriverRequest request) {
        Driver driver = findDriverOrThrow(id);
        String normalizedEmail = request.email().trim().toLowerCase();
        String normalizedLicense = request.licenseNumber().trim().toUpperCase();

        if (driverRepository.existsByEmailIgnoreCaseAndIdNot(normalizedEmail, id)) {
            throw new DuplicateResourceException("Un autre chauffeur utilise déjà l'email '" + normalizedEmail + "'");
        }
        if (driverRepository.existsByLicenseNumberIgnoreCaseAndIdNot(normalizedLicense, id)) {
            throw new DuplicateResourceException("Un autre chauffeur utilise déjà le permis '" + normalizedLicense + "'");
        }

        driverMapper.updateEntity(driver, request);
        return driverMapper.toResponse(driverRepository.save(driver));
    }

    @Override
    @Transactional
    public DriverResponse updateDriverStatus(Long id, DriverStatus status) {
        Driver driver = findDriverOrThrow(id);
        driver.setStatus(status);
        return driverMapper.toResponse(driverRepository.save(driver));
    }

    @Override
    public HosRemainingResponse getHosRemaining(Long id) {
        Driver driver = findDriverOrThrow(id);
        int max = driver.getMaxDailyDrivingMinutes() != null
                ? driver.getMaxDailyDrivingMinutes()
                : Driver.DEFAULT_MAX_DAILY_DRIVING_MINUTES;
        int used = driver.getUsedDrivingMinutesToday() != null
                ? driver.getUsedDrivingMinutesToday()
                : 0;
        return new HosRemainingResponse(
                driver.getId(),
                driver.getFullName(),
                max,
                used,
                driver.getRemainingDrivingMinutes()
        );
    }

    private Driver findDriverOrThrow(Long id) {
        return driverRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Chauffeur introuvable avec l'id : " + id));
    }
}
