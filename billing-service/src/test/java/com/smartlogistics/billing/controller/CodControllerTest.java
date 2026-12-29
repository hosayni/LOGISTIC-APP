package com.smartlogistics.billing.controller;

import com.smartlogistics.billing.client.DriverIdentityClient;
import com.smartlogistics.billing.dto.CodHandoverRequest;
import com.smartlogistics.billing.entity.CodCustodyEntry;
import com.smartlogistics.billing.service.CodLedgerService;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CodControllerTest {

    @Test
    void driverCannotHandoverFromAnotherDriversAccount() {
        CodLedgerService ledger = mock(CodLedgerService.class);
        DriverIdentityClient driverClient = mock(DriverIdentityClient.class);
        when(driverClient.findDriverIdByUserId(3L)).thenReturn(Optional.of(10L));

        CodController controller = new CodController(ledger, driverClient);
        CodHandoverRequest forged = new CodHandoverRequest("SL-1", "DRIVER:99", "DEPOT_SAFE");

        assertThatThrownBy(() -> controller.handover(forged, "DRIVER", 3L))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);

        verifyNoInteractions(ledger);
    }

    @Test
    void driverWithoutUserIdHeaderIsForbidden() {
        CodLedgerService ledger = mock(CodLedgerService.class);
        DriverIdentityClient driverClient = mock(DriverIdentityClient.class);
        CodController controller = new CodController(ledger, driverClient);
        CodHandoverRequest req = new CodHandoverRequest("SL-1", "DRIVER:10", "DEPOT_SAFE");

        assertThatThrownBy(() -> controller.handover(req, "DRIVER", null))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);

        verifyNoInteractions(ledger);
    }

    @Test
    void driverCanHandoverFromOwnAccountToDepotSafe() {
        CodLedgerService ledger = mock(CodLedgerService.class);
        DriverIdentityClient driverClient = mock(DriverIdentityClient.class);
        CodCustodyEntry expected = new CodCustodyEntry();
        when(driverClient.findDriverIdByUserId(3L)).thenReturn(Optional.of(10L));
        when(ledger.handover(any())).thenReturn(expected);

        CodController controller = new CodController(ledger, driverClient);
        CodHandoverRequest valid = new CodHandoverRequest("SL-1", "DRIVER:10", "DEPOT_SAFE");

        CodCustodyEntry result = controller.handover(valid, "DRIVER", 3L);
        assertThat(result).isSameAs(expected);
        verify(ledger).handover(valid);
    }

    @Test
    void driverCannotHandoverToNonDepotSafeDestination() {
        CodLedgerService ledger = mock(CodLedgerService.class);
        DriverIdentityClient driverClient = mock(DriverIdentityClient.class);
        when(driverClient.findDriverIdByUserId(3L)).thenReturn(Optional.of(10L));
        CodController controller = new CodController(ledger, driverClient);
        CodHandoverRequest badDest = new CodHandoverRequest("SL-1", "DRIVER:10", "BANK");

        assertThatThrownBy(() -> controller.handover(badDest, "DRIVER", 3L))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);

        verifyNoInteractions(ledger);
    }
}
