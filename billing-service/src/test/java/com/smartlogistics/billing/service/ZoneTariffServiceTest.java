package com.smartlogistics.billing.service;

import com.smartlogistics.billing.dto.ShippingRateRequest;
import com.smartlogistics.billing.entity.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ZoneTariffServiceTest {
    private final TariffService service = new TariffService();

    @Test void roundsBillableWeightUpToHalfKgUsingVolumetricWeight() {
        var request = new ShippingRateRequest("Z1_METRO", "Z2_REGIONAL", new BigDecimal("1.01"),
                new BigDecimal("30"), new BigDecimal("20"), new BigDecimal("20"), LocalDate.of(2026, 1, 1), Map.of());
        assertEquals(new BigDecimal("2.5"), service.billableWeight(request));
    }

    @Test void usesHalfOpenWeightBoundsAndRoundsMoneyHalfUp() {
        RateBracket lower = bracket("0", "2", 0, "10.00", "1.00");
        RateBracket upper = bracket("2", "5", 0, "20.005", "0.00");
        var request = new ShippingRateRequest("Z1_METRO", "Z2_REGIONAL", new BigDecimal("2"),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, LocalDate.of(2026, 1, 1), Map.of());
        var lines = service.calculateShipping(request, List.of(lower, upper), List.of(), 7L);
        assertEquals(1, lines.size());
        assertEquals(new BigDecimal("20.01"), lines.get(0).lineTotalHt);
        assertEquals(InvoiceLineItem.LineType.BASE_FREIGHT, lines.get(0).lineType);
    }

    @Test void addsActiveFuelSurchargeAndOptionalAccessorialLines() {
        RateBracket bracket = bracket("0", "10", 1, "100", "0"); bracket.destZoneCode = "Z3_REMOTE";
        FuelSurchargeIndex index = new FuelSurchargeIndex(); index.effectiveFrom=LocalDate.of(2026, 3, 1);
        index.effectiveTo=LocalDate.of(2026, 3, 31); index.surchargePercent=new BigDecimal("12.5");
        var request = new ShippingRateRequest("Z1_METRO", "Z3_REMOTE", BigDecimal.ONE,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, LocalDate.of(2026, 3, 31),
                Map.of("REMOTE_AREA", new BigDecimal("15"), "COD_HANDLING", new BigDecimal("5")));
        var lines = service.calculateShipping(request, List.of(bracket), List.of(index), 8L);
        assertEquals(4, lines.size());
        assertEquals(new BigDecimal("12.50"), lines.get(1).lineTotalHt);
        assertEquals(new BigDecimal("20.00"), lines.get(2).lineTotalHt.add(lines.get(3).lineTotalHt));
        assertTrue(lines.stream().allMatch(line -> line.invoiceId.equals(8L) && line.vatRate.equals(new BigDecimal("0.20"))));
    }

    private static RateBracket bracket(String min, String max, int priority, String base, String extra) {
        RateBracket b = new RateBracket(); b.originZoneCode="Z1_METRO"; b.destZoneCode="Z2_REGIONAL";
        b.minWeightKg=new BigDecimal(min); b.maxWeightKg=new BigDecimal(max); b.priority=priority;
        b.basePrice=new BigDecimal(base); b.perExtraKgPrice=new BigDecimal(extra); return b;
    }
}
