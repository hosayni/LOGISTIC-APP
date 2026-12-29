package com.smartlogistics.billing.service;

import com.smartlogistics.billing.dto.CalculateRequest;
import com.smartlogistics.billing.dto.ShippingRateRequest;
import com.smartlogistics.billing.entity.*;
import java.math.*;
import java.time.LocalDate;
import java.util.*;
import org.springframework.stereotype.Service;

@Service
public class TariffService {
    private static final BigDecimal FIVE = new BigDecimal("0.5");
    private static final BigDecimal VAT_RATE = new BigDecimal("0.20");

    public BigDecimal calculate(CalculateRequest r, TariffRule t) {
        if (!t.active) throw new IllegalStateException("No active tariff rule");
        BigDecimal v=t.baseFee.add(t.pricePerKg.multiply(r.weightKg())).add(t.pricePerM3.multiply(r.volumeM3())).add(t.pricePerKm.multiply(r.distanceKm()));
        if("EXPRESS".equalsIgnoreCase(r.priority())) v=v.multiply(t.expressMultiplier);
        else if(!"STANDARD".equalsIgnoreCase(r.priority())) throw new IllegalArgumentException("Priority must be STANDARD or EXPRESS");
        return money(v);
    }

    public BigDecimal billableWeight(ShippingRateRequest request) {
        requireNonNegative(request.actualWeightKg(), "actualWeightKg");
        BigDecimal volumetric = request.lengthCm().multiply(request.widthCm()).multiply(request.heightCm())
                .divide(new BigDecimal("5000"), 8, RoundingMode.HALF_UP);
        BigDecimal raw = request.actualWeightKg().max(volumetric);
        return raw.divide(FIVE, 0, RoundingMode.CEILING).multiply(FIVE).setScale(1, RoundingMode.HALF_UP);
    }

    public List<InvoiceLineItem> calculateShipping(ShippingRateRequest request, List<RateBracket> brackets,
            List<FuelSurchargeIndex> surchargeIndices, Long invoiceId) {
        Objects.requireNonNull(request.shipmentDate(), "shipmentDate is required");
        BigDecimal weight = billableWeight(request);
        RateBracket bracket = brackets.stream()
                .filter(b -> Objects.equals(b.originZoneCode, request.originZoneCode()) && Objects.equals(b.destZoneCode, request.destZoneCode()))
                .filter(b -> weight.compareTo(b.minWeightKg) >= 0 && weight.compareTo(b.maxWeightKg) < 0)
                .min(Comparator.comparingInt(b -> b.priority)).orElseThrow(() -> new IllegalArgumentException("No rate bracket for zones and billable weight"));
        BigDecimal base = bracket.basePrice.add(weight.subtract(bracket.minWeightKg).max(BigDecimal.ZERO).multiply(bracket.perExtraKgPrice));
        List<InvoiceLineItem> lines = new ArrayList<>();
        lines.add(line(invoiceId, InvoiceLineItem.LineType.BASE_FREIGHT, "Base freight " + request.originZoneCode() + " → " + request.destZoneCode(), base));

        surchargeIndices.stream().filter(i -> !request.shipmentDate().isBefore(i.effectiveFrom)
                        && (i.effectiveTo == null || !request.shipmentDate().isAfter(i.effectiveTo)))
                .max(Comparator.comparing(i -> i.effectiveFrom))
                .ifPresent(index -> lines.add(line(invoiceId, InvoiceLineItem.LineType.FUEL_SURCHARGE, "Fuel surcharge " + index.surchargePercent + "%",
                        money(base.multiply(index.surchargePercent).divide(new BigDecimal("100"), 8, RoundingMode.HALF_UP)))));
        if (request.accessorialFees() != null) request.accessorialFees().entrySet().stream()
                .filter(e -> Set.of("COD_HANDLING", "REMOTE_AREA", "RTO").contains(e.getKey()))
                .sorted(Map.Entry.comparingByKey())
                .forEach(e -> lines.add(line(invoiceId, InvoiceLineItem.LineType.ACCESSORIAL, e.getKey(), e.getValue())));
        return List.copyOf(lines);
    }

    private static InvoiceLineItem line(Long invoiceId, InvoiceLineItem.LineType type, String description, BigDecimal amount) {
        InvoiceLineItem line = new InvoiceLineItem(); line.invoiceId=invoiceId; line.lineType=type; line.description=description;
        line.unitPrice=money(amount); line.quantity=BigDecimal.ONE; line.lineTotalHt=line.unitPrice; line.vatRate=VAT_RATE;
        return line;
    }
    private static BigDecimal money(BigDecimal value) { return value.setScale(2, RoundingMode.HALF_UP); }
    private static void requireNonNegative(BigDecimal value, String name) {
        if (value == null || value.signum() < 0) throw new IllegalArgumentException(name + " must be non-negative");
    }
}
