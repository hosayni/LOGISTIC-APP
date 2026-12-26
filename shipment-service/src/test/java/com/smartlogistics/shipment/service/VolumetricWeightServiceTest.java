package com.smartlogistics.shipment.service;

import com.smartlogistics.shipment.dto.ParcelRequest;
import com.smartlogistics.shipment.dto.ShipmentQuoteRequest;
import com.smartlogistics.shipment.dto.ShipmentQuoteResponse;
import com.smartlogistics.shipment.entity.Priority;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class VolumetricWeightServiceTest {

    private final VolumetricWeightService service = new VolumetricWeightService();

    @Test
    void calculateParcelWeights_shouldUseVolumetricWhenLargerThanActual() {
        ParcelRequest req = new ParcelRequest(
                2.5,
                null,
                false,
                new BigDecimal("50"),
                new BigDecimal("40"),
                new BigDecimal("30"),
                5000
        );

        VolumetricWeightService.ParcelWeightResult result = service.calculateParcelWeights(req);

        assertThat(result.actualWeightKg()).isEqualByComparingTo("2.50");
        assertThat(result.volumetricWeightKg()).isEqualByComparingTo("12.00");
        assertThat(result.billableWeightKg()).isEqualByComparingTo("12.00");
        assertThat(result.volumeM3()).isEqualTo(0.06);
    }

    @Test
    void calculateParcelWeights_shouldUseActualWhenLargerThanVolumetric() {
        ParcelRequest req = new ParcelRequest(
                25.0,
                null,
                true,
                new BigDecimal("30"),
                new BigDecimal("20"),
                new BigDecimal("10"),
                5000
        );

        VolumetricWeightService.ParcelWeightResult result = service.calculateParcelWeights(req);

        assertThat(result.actualWeightKg()).isEqualByComparingTo("25.00");
        assertThat(result.volumetricWeightKg()).isEqualByComparingTo("1.20");
        assertThat(result.billableWeightKg()).isEqualByComparingTo("25.00");
    }

    @Test
    void calculateQuote_shouldSumAllParcels() {
        ShipmentQuoteRequest quoteRequest = new ShipmentQuoteRequest(
                Priority.EXPRESS,
                List.of(
                        new ParcelRequest(2.0, null, false, new BigDecimal("50"), new BigDecimal("40"), new BigDecimal("30"), 5000),
                        new ParcelRequest(15.0, null, true, new BigDecimal("20"), new BigDecimal("20"), new BigDecimal("20"), 5000)
                )
        );

        ShipmentQuoteResponse quote = service.calculateQuote(quoteRequest);

        assertThat(quote.totalActualWeightKg()).isEqualByComparingTo("17.00");
        assertThat(quote.totalVolumetricWeightKg()).isEqualByComparingTo("13.60");
        assertThat(quote.totalBillableWeightKg()).isEqualByComparingTo("27.00");
        assertThat(quote.parcels()).hasSize(2);
    }
}
