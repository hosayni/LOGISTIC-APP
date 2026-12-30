package com.smartlogistics.driver.service;

import com.smartlogistics.driver.dto.DriverRequest;
import com.smartlogistics.driver.dto.DriverResponse;
import com.smartlogistics.driver.dto.HosRemainingResponse;
import com.smartlogistics.driver.entity.AssignmentStatus;
import com.smartlogistics.driver.entity.Driver;
import com.smartlogistics.driver.entity.DriverStatus;
import com.smartlogistics.driver.exception.BusinessRuleException;
import com.smartlogistics.driver.exception.DuplicateResourceException;
import com.smartlogistics.driver.exception.ResourceNotFoundException;
import com.smartlogistics.driver.mapper.DriverMapper;
import com.smartlogistics.driver.repository.AssignmentRepository;
import com.smartlogistics.driver.repository.DriverRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class DriverServiceImpl implements DriverService {

    private final DriverRepository driverRepository;
    private final DriverMapper driverMapper;
    private final DriverShiftService driverShiftService;
    private final AssignmentRepository assignmentRepository;

    public DriverServiceImpl(DriverRepository driverRepository, DriverMapper driverMapper) {
        this(driverRepository, driverMapper, null, null);
    }

    @Autowired
    public DriverServiceImpl(
            DriverRepository driverRepository,
            DriverMapper driverMapper,
            @Autowired(required = false) DriverShiftService driverShiftService,
            @Autowired(required = false) AssignmentRepository assignmentRepository
    ) {
        this.driverRepository = driverRepository;
        this.driverMapper = driverMapper;
        this.driverShiftService = driverShiftService;
        this.assignmentRepository = assignmentRepository;
    }

    @Override
    @Transactional
    public DriverResponse createDriver(DriverRequest request) {
        checkAccount(request.userId());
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
                .map(this::toDriverResponseWithDailyHos)
                .toList();
    }

    @Override
    public DriverResponse getDriverById(Long id) {
        return toDriverResponseWithDailyHos(findDriverOrThrow(id));
    }

    @Override
    public DriverResponse getDriverByEmail(String email) {
        Driver driver = driverRepository.findByEmailIgnoreCase(email.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Chauffeur introuvable avec l'email : " + email));
        return toDriverResponseWithDailyHos(driver);
    }

    @Override
    public DriverResponse getDriverByUserId(Long userId) {
        Driver driver = driverRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Aucun chauffeur lié au compte userId=" + userId));
        return toDriverResponseWithDailyHos(driver);
    }

    @Override
    public List<DriverResponse> getAvailableDrivers() {
        return driverRepository.findByStatus(DriverStatus.AVAILABLE).stream()
                .map(this::toDriverResponseWithDailyHos)
                .toList();
    }

    @Override
    @Transactional
    public DriverResponse updateDriver(Long id, DriverRequest request) {
        Driver driver = findDriverOrThrow(id);
        if (request.userId() != null && !request.userId().equals(driver.getUserId())) {
            if (driver.getStatus() == DriverStatus.ON_DELIVERY)
                throw new com.smartlogistics.driver.exception.BusinessRuleException("Chauffeur en tournée");
            checkAccount(request.userId());
        }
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
    @Transactional
    public void deleteDriver(Long id) {
        Driver driver = findDriverOrThrow(id);
        if (driver.getStatus() == DriverStatus.ON_DELIVERY
                || (assignmentRepository != null && assignmentRepository.existsByDriverIdAndStatus(id, AssignmentStatus.ACTIVE))) {
            throw new BusinessRuleException(
                    "Impossible de supprimer le chauffeur '" + driver.getFullName()
                            + "' car il a une mission active en cours."
            );
        }
        driverRepository.delete(driver);
    }

    @Override
    public HosRemainingResponse getHosRemaining(Long id) {
        Driver driver = findDriverOrThrow(id);
        int max = driver.getMaxDailyDrivingMinutes() != null
                ? driver.getMaxDailyDrivingMinutes()
                : Driver.DEFAULT_MAX_DAILY_DRIVING_MINUTES;
        int used = resolveUsedMinutesToday(driver);
        int remaining = Math.max(0, max - used);
        return new HosRemainingResponse(
                driver.getId(),
                driver.getFullName(),
                max,
                used,
                remaining
        );
    }

    private DriverResponse toDriverResponseWithDailyHos(Driver driver) {
        DriverResponse base = driverMapper.toResponse(driver);
        if (driverShiftService == null || driver.getId() == null) {
            return base;
        }
        int used = driverShiftService.computeTodayDrivingMinutes(driver.getId());
        int max = base.maxDailyDrivingMinutes() != null
                ? base.maxDailyDrivingMinutes()
                : Driver.DEFAULT_MAX_DAILY_DRIVING_MINUTES;
        int remaining = Math.max(0, max - used);
        return new DriverResponse(
                base.id(),
                base.userId(),
                base.fullName(),
                base.email(),
                base.phone(),
                base.licenseNumber(),
                base.licenseCategory(),
                base.licenseClasses(),
                base.licenseExpiryDate(),
                base.licenseExpired(),
                max,
                used,
                remaining,
                base.status(),
                base.createdAt(),
                base.updatedAt()
        );
    }

    private int resolveUsedMinutesToday(Driver driver) {
        if (driverShiftService != null && driver.getId() != null) {
            return driverShiftService.computeTodayDrivingMinutes(driver.getId());
        }
        return driver.getUsedDrivingMinutesToday() != null ? driver.getUsedDrivingMinutesToday() : 0;
    }

    private void checkAccount(Long userId) {
        if (userId != null && driverRepository.findByUserId(userId).isPresent())
            throw new DuplicateResourceException("Compte déjà lié à un chauffeur");
    }

    private Driver findDriverOrThrow(Long id) {
        return driverRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Chauffeur introuvable avec l'id : " + id));
    }
}
