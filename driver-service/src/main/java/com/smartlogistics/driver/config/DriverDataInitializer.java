package com.smartlogistics.driver.config;

import com.smartlogistics.driver.entity.Driver;
import com.smartlogistics.driver.entity.DriverStatus;
import com.smartlogistics.driver.repository.DriverRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

@Slf4j
@Component
@RequiredArgsConstructor
public class DriverDataInitializer implements CommandLineRunner {

    private static final String DEMO_DRIVER_EMAIL = "driver@smartlogistics.com";
    private static final String DEMO_DRIVER_LICENSE = "MA-DRV-0001";
    // Aligné avec l'ordre de seed dans client-service (ADMIN=1, CLIENT=2, DRIVER=3) sur base neuve
    private static final Long DEMO_DRIVER_USER_ID = 3L;

    private final DriverRepository driverRepository;

    @Override
    @Transactional
    public void run(String... args) {
        if (driverRepository.existsByEmailIgnoreCase(DEMO_DRIVER_EMAIL)
                || driverRepository.existsByLicenseNumberIgnoreCase(DEMO_DRIVER_LICENSE)) {
            return;
        }

        Driver driver = Driver.builder()
                .userId(DEMO_DRIVER_USER_ID)
                .fullName("Chauffeur Démo")
                .email(DEMO_DRIVER_EMAIL)
                .phone("+212611223344")
                .licenseNumber(DEMO_DRIVER_LICENSE)
                .licenseCategory("C")
                .licenseClasses("B,C,CE")
                .licenseExpiryDate(LocalDate.now().plusYears(3))
                .maxDailyDrivingMinutes(Driver.DEFAULT_MAX_DAILY_DRIVING_MINUTES)
                .usedDrivingMinutesToday(0)
                .status(DriverStatus.AVAILABLE)
                .build();

        Driver saved = driverRepository.save(driver);
        log.info("Profil chauffeur de démonstration créé : id={}, email={}, userId={}, license={}",
                saved.getId(), saved.getEmail(), saved.getUserId(), saved.getLicenseNumber());
    }
}
