package com.smartlogistics.driver.service;

import com.smartlogistics.driver.controller.AssignmentController;
import com.smartlogistics.driver.entity.*;
import com.smartlogistics.driver.repository.*;
import com.smartlogistics.driver.exception.BusinessRuleException;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DriverIncidentTest {
    private final DriverRepository drivers = mock(DriverRepository.class);
    private final AssignmentRepository missions = mock(AssignmentRepository.class);
    private final DriverIncidentRepository incidents = mock(DriverIncidentRepository.class);
    private final AssignmentController controller = new AssignmentController(null, drivers, missions, incidents);
    private final Assignment mission = Assignment.builder().id(8L).driverId(2L).routePlanId(5L)
            .vehicleId(4L).shipmentId(9L).status(AssignmentStatus.ACTIVE).build();

    @Test void reportsWithoutChangingMission() {
        when(missions.findById(8L)).thenReturn(Optional.of(mission));
        when(incidents.save(any())).thenAnswer(call -> call.getArgument(0));
        for (var type : DriverIncident.Type.values()) {
            var row = controller.report(8L, new AssignmentController.Report(type), "DRIVER");
            assertEquals(type, row.getType());
            assertEquals(4L, row.getVehicleId());
            assertEquals(5L, row.getRoutePlanId());
            assertEquals(AssignmentStatus.ACTIVE, mission.getStatus());
        }
        verify(missions, never()).save(any());
    }

    @Test void blocksForeignMissionAndDriverAccessToAdminHistory() {
        when(drivers.findByUserId(1L)).thenReturn(Optional.of(Driver.builder().id(3L).build()));
        when(missions.findById(8L)).thenReturn(Optional.of(mission));
        assertThrows(ResponseStatusException.class, () -> controller.verifyOwnership("DRIVER",1L,Map.of("id","8")));
        assertThrows(ResponseStatusException.class, () -> controller.verifyOwnership("DRIVER",1L,Map.of()));
    }

    @Test void rejectsClosedMission() {
        mission.setStatus(AssignmentStatus.COMPLETED);
        when(missions.findById(8L)).thenReturn(Optional.of(mission));
        assertThrows(BusinessRuleException.class, () -> controller.report(8L,
                new AssignmentController.Report(DriverIncident.Type.OTHER), "DRIVER"));
        verifyNoInteractions(incidents);
    }
}
