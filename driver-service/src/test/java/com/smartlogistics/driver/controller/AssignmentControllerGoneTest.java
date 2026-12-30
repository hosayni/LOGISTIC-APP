package com.smartlogistics.driver.controller;

import com.smartlogistics.driver.dto.AssignmentRequest;
import com.smartlogistics.driver.repository.AssignmentRepository;
import com.smartlogistics.driver.repository.DriverIncidentRepository;
import com.smartlogistics.driver.repository.DriverRepository;
import com.smartlogistics.driver.service.AssignmentService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class AssignmentControllerGoneTest {

    @Test
    void legacyCreateAssignmentReturns410Gone() {
        AssignmentService service = mock(AssignmentService.class);
        AssignmentController controller = new AssignmentController(
                service, mock(DriverRepository.class), mock(AssignmentRepository.class), mock(DriverIncidentRepository.class));

        var response = controller.create(new AssignmentRequest(1L, 2L, 3L, "legacy"), null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.GONE);
        assertThat(response.getBody()).containsKey("message");
        verifyNoInteractions(service);
    }
}
