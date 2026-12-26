package com.smartlogistics.shipment.service;

import com.smartlogistics.shipment.dto.ParcelRequest;
import com.smartlogistics.shipment.dto.ShipmentQuoteRequest;
import com.smartlogistics.shipment.dto.ShipmentQuoteResponse;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

@Service
public class VolumetricWeightService {

    public static final int DEFAULT_VOLUMETRIC_DIVISOR = 5000;
    private static final BigDecimal CUBIC_CM_PER_M3 = BigDecimal.valueOf(1_000_000L);

    public ParcelWeightResult calculateParcelWeights(ParcelRequest req) {
        int divisor = (req.volumetricDivisor() != null && req.volumetricDivisor() > 0)
                ? req.volumetricDivisor()
                : DEFAULT_VOLUMETRIC_DIVISOR;

        BigDecimal actualWeight = BigDecimal.valueOf(req.weightKg()).setScale(2, RoundingMode.HALF_UP);
        BigDecimal volumetricWeight;
        double volumeM3;

        if (req.lengthCm() != null && req.widthCm() != null && req.heightCm() != null) {
            BigDecimal cubicCm = req.lengthCm().multiply(req.widthCm()).multiply(req.heightCm());
            volumetricWeight = cubicCm.divide(BigDecimal.valueOf(divisor), 2, RoundingMode.HALF_UP);
            volumeM3 = req.volumeM3() != null
                    ? req.volumeM3()
                    : cubicCm.divide(CUBIC_CM_PER_M3, 6, RoundingMode.HALF_UP).doubleValue();
        } else if (req.volumeM3() != null) {
            volumeM3 = req.volumeM3();
            volumetricWeight = BigDecimal.valueOf(volumeM3)
                    .multiply(CUBIC_CM_PER_M3)
                    .divide(BigDecimal.valueOf(divisor), 2, RoundingMode.HALF_UP);
        } else {
            volumeM3 = 0.01;
            volumetricWeight = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }

        BigDecimal billableWeight = actualWeight.max(volumetricWeight).setScale(2, RoundingMode.HALF_UP);
        return new ParcelWeightResult(actualWeight, volumetricWeight, billableWeight, volumeM3, divisor);
    }

    public ShipmentQuoteResponse calculateQuote(ShipmentQuoteRequest request) {
        BigDecimal totalActual = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalVolumetric = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalBillable = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        List<ShipmentQuoteResponse.ParcelQuoteItem> items = new ArrayList<>();

        for (ParcelRequest parcelReq : request.parcels()) {
            ParcelWeightResult result = calculateParcelWeights(parcelReq);
            totalActual = totalActual.add(result.actualWeightKg());
            totalVolumetric = totalVolumetric.add(result.volumetricWeightKg());
            totalBillable = totalBillable.add(result.billableWeightKg());
            items.add(new ShipmentQuoteResponse.ParcelQuoteItem(
                    result.actualWeightKg(),
                    result.volumetricWeightKg(),
                    result.billableWeightKg(),
                    result.volumeM3(),
                    result.volumetricDivisor()
            ));
        }

        return new ShipmentQuoteResponse(totalActual, totalVolumetric, totalBillable, items);
    }

    public record ParcelWeightResult(
            BigDecimal actualWeightKg,
            BigDecimal volumetricWeightKg,
            BigDecimal billableWeightKg,
            double volumeM3,
            int volumetricDivisor
    ) {
    }
}
