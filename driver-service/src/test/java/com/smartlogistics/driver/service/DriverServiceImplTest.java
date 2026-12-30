package com.smartlogistics.driver.service;

import com.smartlogistics.driver.dto.DriverRequest;
import com.smartlogistics.driver.dto.DriverResponse;
import com.smartlogistics.driver.entity.AssignmentStatus;
import com.smartlogistics.driver.entity.Driver;
import com.smartlogistics.driver.entity.DriverStatus;
import com.smartlogistics.driver.exception.BusinessRuleException;
import com.smartlogistics.driver.exception.DuplicateResourceException;
import com.smartlogistics.driver.exception.ResourceNotFoundException;
import com.smartlogistics.driver.mapper.DriverMapper;
import com.smartlogistics.driver.repository.AssignmentRepository;
import com.smartlogistics.driver.repository.DriverRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DriverServiceImplTest {

    @Mock
    private DriverRepository driverRepository;

    @Mock
    private AssignmentRepository assignmentRepository;

    private DriverServiceImpl driverService;

    @BeforeEach
    void setUp() {
        driverService = new DriverServiceImpl(driverRepository, new DriverMapper(), null, assignmentRepository);
    }

    @Test
    void createDriver_shouldPersistAndNormalizeFields() {
        DriverRequest request = new DriverRequest(
                "Hala El Hmaidi",
                "Hala@SmartLogistics.com",
                "+212600000001",
                "ma-12345",
                "c",
                null
        );

        when(driverRepository.existsByEmailIgnoreCase("hala@smartlogistics.com")).thenReturn(false);
        when(driverRepository.existsByLicenseNumberIgnoreCase("MA-12345")).thenReturn(false);
        when(driverRepository.save(any(Driver.class))).thenAnswer(inv -> {
            Driver saved = inv.getArgument(0);
            saved.setId(1L);
            return saved;
        });

        DriverResponse response = driverService.createDriver(request);

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.email()).isEqualTo("hala@smartlogistics.com");
        assertThat(response.licenseNumber()).isEqualTo("MA-12345");
        assertThat(response.licenseCategory()).isEqualTo("C");
        assertThat(response.status()).isEqualTo(DriverStatus.AVAILABLE);
    }

    @Test
    void createDriver_shouldThrowConflictWhenEmailAlreadyExists() {
        DriverRequest request = new DriverRequest(
                "Karim Bennani",
                "karim@smartlogistics.com",
                "+212600000002",
                "MA-99999",
                "B",
                DriverStatus.AVAILABLE
        );
        when(driverRepository.existsByEmailIgnoreCase("karim@smartlogistics.com")).thenReturn(true);

        assertThatThrownBy(() -> driverService.createDriver(request))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("email");
        verify(driverRepository, never()).save(any());
    }

    @Test
    void createDriver_shouldThrowConflictWhenLicenseAlreadyExists() {
        DriverRequest request = new DriverRequest(
                "Karim Bennani",
                "karim@smartlogistics.com",
                "+212600000002",
                "MA-99999",
                "B",
                DriverStatus.AVAILABLE
        );
        when(driverRepository.existsByEmailIgnoreCase("karim@smartlogistics.com")).thenReturn(false);
        when(driverRepository.existsByLicenseNumberIgnoreCase("MA-99999")).thenReturn(true);

        assertThatThrownBy(() -> driverService.createDriver(request))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("permis");
        verify(driverRepository, never()).save(any());
    }

    @Test
    void getAvailableDrivers_shouldReturnOnlyAvailableDrivers() {
        Driver d1 = Driver.builder().id(1L).fullName("Driver 1").email("d1@test.com")
                .phone("0600").licenseNumber("L1").licenseCategory("C").status(DriverStatus.AVAILABLE).build();
        when(driverRepository.findByStatus(DriverStatus.AVAILABLE)).thenReturn(List.of(d1));

        List<DriverResponse> result = driverService.getAvailableDrivers();

        assertThat(result).hasSize(1);
        assertThat(result.get(0).status()).isEqualTo(DriverStatus.AVAILABLE);
    }

    @Test
    void updateDriverStatus_shouldUpdateStatus() {
        Driver d = Driver.builder().id(2L).fullName("Driver 2").email("d2@test.com")
                .phone("0601").licenseNumber("L2").licenseCategory("EC").status(DriverStatus.AVAILABLE).build();
        when(driverRepository.findById(2L)).thenReturn(Optional.of(d));
        when(driverRepository.save(any(Driver.class))).thenAnswer(inv -> inv.getArgument(0));

        DriverResponse updated = driverService.updateDriverStatus(2L, DriverStatus.OFF_DUTY);

        assertThat(updated.status()).isEqualTo(DriverStatus.OFF_DUTY);
    }

    @Test
    void getDriverById_shouldThrowNotFoundWhenMissing() {
        when(driverRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> driverService.getDriverById(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void deleteDriver_shouldDeleteWhenAvailableAndNoActiveAssignments() {
        Driver driver = Driver.builder().id(5L).fullName("Youssef Amrani").email("y@test.com")
                .phone("0605").licenseNumber("L5").licenseCategory("B").status(DriverStatus.AVAILABLE).build();
        when(driverRepository.findById(5L)).thenReturn(Optional.of(driver));
        when(assignmentRepository.existsByDriverIdAndStatus(5L, AssignmentStatus.ACTIVE)).thenReturn(false);

        driverService.deleteDriver(5L);

        verify(driverRepository).delete(driver);
    }

    @Test
    void deleteDriver_shouldRejectWhenDriverIsOnDelivery() {
        Driver driver = Driver.builder().id(6L).fullName("Karim Bennani").email("k@test.com")
                .phone("0606").licenseNumber("L6").licenseCategory("C").status(DriverStatus.ON_DELIVERY).build();
        when(driverRepository.findById(6L)).thenReturn(Optional.of(driver));

        assertThatThrownBy(() -> driverService.deleteDriver(6L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("mission active");
        verify(driverRepository, never()).delete(any());
    }

    @Test
    void deleteDriver_shouldRejectWhenDriverHasActiveAssignment() {
        Driver driver = Driver.builder().id(7L).fullName("Amine Tazi").email("a@test.com")
                .phone("0607").licenseNumber("L7").licenseCategory("B").status(DriverStatus.AVAILABLE).build();
        when(driverRepository.findById(7L)).thenReturn(Optional.of(driver));
        when(assignmentRepository.existsByDriverIdAndStatus(7L, AssignmentStatus.ACTIVE)).thenReturn(true);

        assertThatThrownBy(() -> driverService.deleteDriver(7L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("mission active");
        verify(driverRepository, never()).delete(any());
    }
}
