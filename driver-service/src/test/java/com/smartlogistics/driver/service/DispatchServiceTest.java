package com.smartlogistics.driver.service;

import com.smartlogistics.driver.dto.*;
import com.smartlogistics.driver.exception.BusinessRuleException;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class DispatchServiceTest {
    private final VehicleDto truck = new VehicleDto(1L,"A","A","B","C","TRUCK",1000d,8d,"AVAILABLE");
    private final ShipmentDto first = new ShipmentDto(1L,"A","CREATED",700d,6.5);

    @Test void cumulativeLimits() {
        var exact = new ShipmentDto(2L,"B","CREATED",300d,1.5);
        assertEquals(8d, DispatchService.capacity(truck, List.of(first, exact)).volumeM3());
        for (ShipmentDto invalid : List.of(new ShipmentDto(2L,"B","CREATED",100d,2d),
                new ShipmentDto(2L,"B","CREATED",301d,1d),
                new ShipmentDto(2L,"B","CREATED",null,1d)))
            assertThrows(BusinessRuleException.class, () -> DispatchService.capacity(truck, List.of(first, invalid)));
    }
}
