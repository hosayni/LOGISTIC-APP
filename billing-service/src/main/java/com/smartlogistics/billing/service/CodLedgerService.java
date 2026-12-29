package com.smartlogistics.billing.service;

import com.smartlogistics.billing.dto.*;
import com.smartlogistics.billing.entity.*;
import com.smartlogistics.billing.repository.*;
import java.math.*;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CodLedgerService {
    private static final Pattern DRIVER_ACCOUNT = Pattern.compile("DRIVER:[1-9][0-9]*");
    private final CodCustodyEntryRepository custody;
    private final MerchantRemittanceBatchRepository batches;
    private final MerchantRemittanceItemRepository items;
    public CodLedgerService(CodCustodyEntryRepository custody, MerchantRemittanceBatchRepository batches,
            MerchantRemittanceItemRepository items) { this.custody=custody; this.batches=batches; this.items=items; }

    @Transactional
    public void confirmReceipt(CodCollectRequest request) {
        var receipt = custody.findByTrackingNumberOrderById(request.trackingNumber()).stream()
                .filter(e -> e.status == CodCustodyEntry.Status.COLLECTED).findFirst();
        if (receipt.isEmpty()) {
            collect(request);
            return;
        }
        var existing = receipt.get();
        if (!request.shipmentId().equals(existing.shipmentId) || existing.amount.compareTo(request.amount()) != 0
                || !existing.toAccount.equals("DRIVER:" + request.driverId()))
            throw new IllegalStateException("Encaissement incompatible avec la mission");
    }

    @Transactional
    public void recordOnlineCodPayment(String trackingNumber, Long shipmentId, BigDecimal amount) {
        validateTracking(trackingNumber);
        BigDecimal normalized = money(amount);
        if (normalized.signum() <= 0) {
            throw new IllegalArgumentException("COD amount must be positive");
        }
        if (!custody.existsByTrackingNumberAndStatus(trackingNumber, CodCustodyEntry.Status.COLLECTED)) {
            custody.save(new CodCustodyEntry(
                    trackingNumber, shipmentId, "RECIPIENT", "ONLINE_SIMULATION",
                    normalized, CodCustodyEntry.Status.COLLECTED));
        }
        var latest = custody.findFirstByTrackingNumberOrderByIdDesc(trackingNumber);
        if (latest.isEmpty() || latest.get().status != CodCustodyEntry.Status.DEPOSITED) {
            custody.save(new CodCustodyEntry(
                    trackingNumber, shipmentId, "ONLINE_SIMULATION", "BANK",
                    normalized, CodCustodyEntry.Status.DEPOSITED));
        }
    }

    @Transactional
    public CodCustodyEntry collect(CodCollectRequest request) {
        validateTracking(request.trackingNumber());
        if (request.amount().signum() <= 0) throw new IllegalArgumentException("COD amount must be positive");
        if (custody.existsByTrackingNumberAndStatus(request.trackingNumber(), CodCustodyEntry.Status.COLLECTED))
            throw new IllegalStateException("COD has already been collected for this tracking number");
        return custody.save(new CodCustodyEntry(request.trackingNumber(), request.shipmentId(), "RECIPIENT",
                "DRIVER:" + request.driverId(), money(request.amount()), CodCustodyEntry.Status.COLLECTED));
    }

    @Transactional
    public CodCustodyEntry handover(CodHandoverRequest request) {
        validateTracking(request.trackingNumber());
        CodCustodyEntry previous=custody.findFirstByTrackingNumberOrderByIdDesc(request.trackingNumber())
                .orElseThrow(() -> new IllegalStateException("COD collection not found"));
        if (!previous.toAccount.equals(request.fromAccount())) throw new IllegalStateException("Custody account does not match prior ledger entry");
        CodCustodyEntry.Status nextStatus;
        if (previous.status == CodCustodyEntry.Status.COLLECTED && DRIVER_ACCOUNT.matcher(request.fromAccount()).matches()
                && "DEPOT_SAFE".equals(request.toAccount())) {
            nextStatus=CodCustodyEntry.Status.HANDED_OVER;
        } else if (previous.status == CodCustodyEntry.Status.HANDED_OVER && "DEPOT_SAFE".equals(request.fromAccount())
                && "BANK".equals(request.toAccount())) {
            nextStatus=CodCustodyEntry.Status.DEPOSITED;
        } else throw new IllegalArgumentException("Invalid COD custody transition");
        return custody.save(new CodCustodyEntry(request.trackingNumber(), previous.shipmentId, request.fromAccount(),
                request.toAccount(), previous.amount, nextStatus));
    }

    @Transactional
    public MerchantRemittanceBatch generate(RemittanceGenerateRequest request) {
        Set<String> seen=new HashSet<>();
        BigDecimal gross=BigDecimal.ZERO, delivery=BigDecimal.ZERO, rto=BigDecimal.ZERO;
        List<MerchantRemittanceItem> batchItems=new ArrayList<>();
        for (RemittanceGenerateRequest.ShipmentFee shipment : request.shipments()) {
            validateTracking(shipment.trackingNumber());
            if (!seen.add(shipment.trackingNumber())) throw new IllegalArgumentException("Duplicate trackingNumber in remittance request");
            CodCustodyEntry latest=custody.findFirstByTrackingNumberOrderByIdDesc(shipment.trackingNumber())
                    .orElseThrow(() -> new IllegalArgumentException("Unknown trackingNumber: " + shipment.trackingNumber()));
            List<CodCustodyEntry> history=custody.findByTrackingNumberOrderById(shipment.trackingNumber());
            CodCustodyEntry collected=history.stream().filter(e -> e.status == CodCustodyEntry.Status.COLLECTED).findFirst()
                    .orElseThrow(() -> new IllegalStateException("Missing collection for " + shipment.trackingNumber()));
            if (latest.status != CodCustodyEntry.Status.DEPOSITED || !"BANK".equals(latest.toAccount))
                throw new IllegalStateException("COD must be deposited before remittance: " + shipment.trackingNumber());
            if (items.existsByTrackingNumber(shipment.trackingNumber()))
                throw new IllegalStateException("Tracking number already included in a remittance: " + shipment.trackingNumber());
            gross=gross.add(collected.amount); delivery=delivery.add(money(shipment.deliveryFee())); rto=rto.add(money(shipment.rtoFee()));
            MerchantRemittanceItem item=new MerchantRemittanceItem(); item.trackingNumber=shipment.trackingNumber();
            item.codAmount=collected.amount; item.deliveryFee=money(shipment.deliveryFee()); item.rtoFee=money(shipment.rtoFee()); batchItems.add(item);
        }
        BigDecimal net=money(gross.subtract(delivery).subtract(rto));
        if (net.signum() < 0) throw new IllegalArgumentException("Remittance fees exceed collected COD");
        MerchantRemittanceBatch batch=new MerchantRemittanceBatch(); batch.merchantId=request.merchantId();
        batch.batchNumber=request.batchNumber(); batch.bankRib24=request.bankRib24(); batch.grossCodCollected=money(gross);
        batch.totalDeliveryFees=money(delivery); batch.totalRtoFees=money(rto); batch.netPayoutAmount=net;
        batch.status=MerchantRemittanceBatch.Status.DRAFT; batch=batches.save(batch);
        for (MerchantRemittanceItem item : batchItems) { item.batchId=batch.id; items.save(item); }
        return batch;
    }

    private static BigDecimal money(BigDecimal value) { return value.setScale(2, RoundingMode.HALF_UP); }
    private static void validateTracking(String trackingNumber) {
        if (trackingNumber == null || trackingNumber.isBlank() || !trackingNumber.equals(trackingNumber.trim()))
            throw new IllegalArgumentException("trackingNumber must be supplied exactly");
    }
}
