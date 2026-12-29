package com.smartlogistics.billing.service;

import com.smartlogistics.billing.dto.*;
import com.smartlogistics.billing.entity.*;
import com.smartlogistics.billing.repository.*;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CodLedgerServiceTest {
    private final CodCustodyEntryRepository custody=mock(CodCustodyEntryRepository.class);
    private final MerchantRemittanceBatchRepository batches=mock(MerchantRemittanceBatchRepository.class);
    private final MerchantRemittanceItemRepository items=mock(MerchantRemittanceItemRepository.class);
    private final CodLedgerService service=new CodLedgerService(custody, batches, items);

    @Test void replayMustMatchOriginalReceipt() {
        var prior = new CodCustodyEntry("TRK-001", 31L, "RECIPIENT", "DRIVER:8", BigDecimal.TEN, CodCustodyEntry.Status.COLLECTED);
        when(custody.findByTrackingNumberOrderById("TRK-001")).thenReturn(List.of(prior));
        service.confirmReceipt(new CodCollectRequest("TRK-001", 31L, 8L, BigDecimal.TEN));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> service.confirmReceipt(new CodCollectRequest("TRK-001", 31L, 8L, BigDecimal.ONE)));
        verify(custody, never()).save(any());
    }

    @Test void collectionCreatesRecipientToDriverLedgerEntry() {
        CodCollectRequest request=new CodCollectRequest("TRK-001", 31L, 8L, new BigDecimal("125.50"));
        when(custody.save(any())).thenAnswer(call -> call.getArgument(0));
        CodCustodyEntry entry=service.collect(request);
        assertEquals("RECIPIENT", entry.fromAccount);
        assertEquals("DRIVER:8", entry.toAccount);
        assertEquals(CodCustodyEntry.Status.COLLECTED, entry.status);
        assertEquals(new BigDecimal("125.50"), entry.amount);
    }

    @Test void remittanceReconcilesExactTrackingNumbersAndCalculatesNetPayout() {
        CodCustodyEntry collected=new CodCustodyEntry("TRK-001", 31L, "RECIPIENT", "DRIVER:8",
                new BigDecimal("125.50"), CodCustodyEntry.Status.COLLECTED);
        CodCustodyEntry deposited=new CodCustodyEntry("TRK-001", 31L, "DEPOT_SAFE", "BANK",
                new BigDecimal("125.50"), CodCustodyEntry.Status.DEPOSITED);
        when(custody.findFirstByTrackingNumberOrderByIdDesc("TRK-001")).thenReturn(Optional.of(deposited));
        when(custody.findByTrackingNumberOrderById("TRK-001")).thenReturn(List.of(collected, deposited));
        when(items.existsByTrackingNumber("TRK-001")).thenReturn(false);
        when(batches.save(any())).thenAnswer(call -> { MerchantRemittanceBatch batch=call.getArgument(0); batch.id=5L; return batch; });
        when(items.save(any())).thenAnswer(call -> call.getArgument(0));
        var request=new RemittanceGenerateRequest(99L, "REM-2026-01", "123456789012345678901234", List.of(
                new RemittanceGenerateRequest.ShipmentFee("TRK-001", new BigDecimal("10.00"), new BigDecimal("5.50"))));

        MerchantRemittanceBatch batch=service.generate(request);
        assertEquals(new BigDecimal("125.50"), batch.grossCodCollected);
        assertEquals(new BigDecimal("10.00"), batch.totalDeliveryFees);
        assertEquals(new BigDecimal("5.50"), batch.totalRtoFees);
        assertEquals(new BigDecimal("110.00"), batch.netPayoutAmount);
        assertEquals(MerchantRemittanceBatch.Status.DRAFT, batch.status);
        verify(items).save(argThat(item -> item.batchId.equals(5L) && item.trackingNumber.equals("TRK-001")));
    }

    @Test void rejectsDuplicateTrackingNumberInRemittance() {
        var fee=new RemittanceGenerateRequest.ShipmentFee("TRK-001", BigDecimal.ZERO, BigDecimal.ZERO);
        var request=new RemittanceGenerateRequest(99L, "REM-2026-02", "123456789012345678901234", List.of(fee, fee));
        assertThrows(IllegalArgumentException.class, () -> service.generate(request));
        verifyNoInteractions(batches, items);
    }
}
