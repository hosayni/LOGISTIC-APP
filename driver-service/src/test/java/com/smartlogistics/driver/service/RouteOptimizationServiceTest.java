package com.smartlogistics.driver.service;

import com.smartlogistics.driver.dto.RouteOptimizeRequest;
import com.smartlogistics.driver.dto.RoutePlanResponse;
import com.smartlogistics.driver.dto.RouteStopInput;
import com.smartlogistics.driver.entity.RoutePlan;
import com.smartlogistics.driver.entity.RoutePlanStatus;
import com.smartlogistics.driver.entity.RouteStop;
import com.smartlogistics.driver.exception.BusinessRuleException;
import com.smartlogistics.driver.repository.RoutePlanRepository;
import com.smartlogistics.driver.repository.RouteStopRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RouteOptimizationServiceTest {

    @Mock
    private RoutePlanRepository routePlanRepository;

    @Mock
    private RouteStopRepository routeStopRepository;

    private RouteOptimizationService service;

    @BeforeEach
    void setUp() {
        service = new RouteOptimizationService(routePlanRepository, routeStopRepository);
    }

    @Test
    void optimize_shouldReduceOrEqualInitialDistanceUsingHaversineFallback() {
        // Dépôt Casablanca + arrêts volontairement désordonnés (Casa -> Tanger -> Rabat -> Marrakech)
        List<double[]> coords = List.of(
                new double[]{33.5731, -7.5898}, // depot Casablanca
                new double[]{35.7595, -5.8340}, // stop 1 Tanger
                new double[]{34.0209, -6.8416}, // stop 2 Rabat
                new double[]{31.6295, -7.9811}  // stop 3 Marrakech
        );
        double[][] matrix = service.buildHaversineMatrix(coords);
        double initialDistance = service.computeTotalDistanceKm(matrix, List.of(1, 2, 3));

        when(routePlanRepository.save(any(RoutePlan.class))).thenAnswer(inv -> {
            RoutePlan p = inv.getArgument(0);
            if (p.getId() == null) p.setId(1L);
            return p;
        });
        when(routeStopRepository.save(any(RouteStop.class))).thenAnswer(inv -> inv.getArgument(0));

        RouteOptimizeRequest request = new RouteOptimizeRequest(
                LocalDate.now(),
                1L,
                10L,
                5000.0,
                33.5731,
                -7.5898,
                List.of(
                        new RouteStopInput(101L, 35.7595, -5.8340, 200.0),
                        new RouteStopInput(102L, 34.0209, -6.8416, 150.0),
                        new RouteStopInput(103L, 31.6295, -7.9811, 300.0)
                )
        );

        RoutePlanResponse response = service.optimize(request);

        assertThat(response.status()).isEqualTo(RoutePlanStatus.OPTIMIZED);
        assertThat(response.distanceSource()).isEqualTo("HAVERSINE");
        assertThat(response.stops()).hasSize(3);
        assertThat(response.totalDistanceKm()).isLessThanOrEqualTo(initialDistance);
    }

    @Test
    void optimize_shouldRejectWhenTotalWeightExceedsVehiclePayload() {
        RouteOptimizeRequest request = new RouteOptimizeRequest(
                LocalDate.now(),
                1L,
                10L,
                300.0,
                33.5731,
                -7.5898,
                List.of(
                        new RouteStopInput(101L, 34.0209, -6.8416, 200.0),
                        new RouteStopInput(102L, 35.7595, -5.8340, 200.0)
                )
        );

        assertThatThrownBy(() -> service.optimize(request))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Charge totale");
    }
}
