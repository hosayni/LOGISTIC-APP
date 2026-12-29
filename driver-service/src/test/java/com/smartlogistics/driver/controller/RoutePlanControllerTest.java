package com.smartlogistics.driver.controller;

import com.smartlogistics.driver.dto.RoutePlanResponse;
import com.smartlogistics.driver.entity.Driver;
import com.smartlogistics.driver.entity.RoutePlan;
import com.smartlogistics.driver.entity.RoutePlanStatus;
import com.smartlogistics.driver.repository.DriverRepository;
import com.smartlogistics.driver.repository.RoutePlanRepository;
import com.smartlogistics.driver.service.RouteOptimizationService;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class RoutePlanControllerTest {

    @Test
    void driverCannotAccessAnotherDriversRoutePlan() {
        RouteOptimizationService service = mock(RouteOptimizationService.class);
        RoutePlanRepository plans = mock(RoutePlanRepository.class);
        DriverRepository drivers = mock(DriverRepository.class);

        when(drivers.findByUserId(3L)).thenReturn(Optional.of(Driver.builder().id(10L).userId(3L).build()));
        when(plans.findById(77L)).thenReturn(Optional.of(RoutePlan.builder().id(77L).driverId(99L).build()));

        RoutePlanController controller = new RoutePlanController(service, plans, drivers);

        assertThatThrownBy(() -> controller.getPlan(77L, "DRIVER", 3L))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);

        verifyNoInteractions(service);
    }

    @Test
    void driverCanAccessOwnRoutePlanAndAdminCanAccessAny() {
        RouteOptimizationService service = mock(RouteOptimizationService.class);
        RoutePlanRepository plans = mock(RoutePlanRepository.class);
        DriverRepository drivers = mock(DriverRepository.class);
        RoutePlanResponse response = new RoutePlanResponse(
                77L, LocalDate.now(), RoutePlanStatus.DISPATCHED, 12.0, 20, "HAVERSINE", Instant.now(), List.of());

        when(drivers.findByUserId(3L)).thenReturn(Optional.of(Driver.builder().id(10L).userId(3L).build()));
        when(plans.findById(77L)).thenReturn(Optional.of(RoutePlan.builder().id(77L).driverId(10L).build()));
        when(service.getPlanById(77L)).thenReturn(response);

        RoutePlanController controller = new RoutePlanController(service, plans, drivers);

        assertThat(controller.getPlan(77L, "DRIVER", 3L).getBody()).isEqualTo(response);
        assertThat(controller.getPlan(77L, "ADMIN", 1L).getBody()).isEqualTo(response);
    }
}
