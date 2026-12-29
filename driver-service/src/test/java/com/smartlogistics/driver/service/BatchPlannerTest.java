package com.smartlogistics.driver.service;

import com.smartlogistics.driver.client.ShipmentFeignClient.Candidate;
import com.smartlogistics.driver.dto.VehicleDto;
import com.smartlogistics.driver.entity.Driver;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class BatchPlannerTest {
    private Driver driver(long id, String licence) {
        return Driver.builder().id(id).userId(id).licenseClasses(licence).build();
    }

    private VehicleDto van(long id) {
        return new VehicleDto(id,"","","","","VAN",50d,2d,"AVAILABLE");
    }

    private Candidate shipment(long id, double weight, double volume) {
        return new Candidate(id, "STANDARD", weight, volume, "A", null, null, null);
    }

    @Test void respectsBothLimitsAndDoesNotReuseResources() {
        var input = new BatchPlanner.Input("A","",List.of(1L,2L,3L,4L), 25);
        var result = BatchPlanner.distribute(input,
                List.of(shipment(1,30,1),shipment(2,22,2),shipment(3,20,1),shipment(4,5,0.1)),
                Set.of(),List.of(driver(1,"B"),driver(2,"B")),List.of(van(1), van(2)));
        assertEquals(2, result.routes().size());
        assertEquals(List.of(1L,3L), result.routes().get(0).shipmentIds());
        assertEquals(List.of(2L), result.routes().get(1).shipmentIds());
        assertNotEquals(result.routes().get(0).driverId(), result.routes().get(1).driverId());
        assertNotEquals(result.routes().get(0).vehicleId(), result.routes().get(1).vehicleId());
        assertEquals(4L, result.excluded().get(0).shipmentId());
    }

    @Test void givesExpressPriorityAndUsesNearestStopWithinLimit() {
        var input = new BatchPlanner.Input("A","",List.of(1L,2L,3L), 2);
        var rows = List.of(new Candidate(1L,"STANDARD",10d,0.3,"A",null,32d,-6d),
                new Candidate(2L,"EXPRESS",2d,0.3,"A",null,34d,-6d),
                new Candidate(3L,"STANDARD",8d,0.3,"A",null,34.01,-6d));
        var result = BatchPlanner.distribute(input,rows,Set.of(),List.of(driver(1,"B")),List.of(van(1)));
        assertEquals(List.of(2L,3L), result.routes().get(0).shipmentIds());
        assertEquals(1L, result.excluded().get(0).shipmentId());
    }

    @Test void neverSilentlyDropsMissingBlockedOrBusyShipments() {
        var input = new BatchPlanner.Input("A","",List.of(1L,2L,3L,4L,5L,6L), 2);
        var rows = List.of(new Candidate(1L,"STANDARD",1d,1d,"B",null,null,null),
                new Candidate(2L,"STANDARD",1d,1d,"A","Reprise demain",null,null),
                shipment(3,1,1),shipment(4,51,1),shipment(5,1,1));
        var result = BatchPlanner.distribute(input,rows,Set.of(3L),List.of(driver(1,"A")),List.of(van(1)));
        assertTrue(result.routes().isEmpty());
        assertEquals(6,result.excluded().size());
        assertEquals("Reprise demain",result.excluded().get(1).reason());
    }
}
