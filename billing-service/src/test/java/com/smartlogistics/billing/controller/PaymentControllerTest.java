package com.smartlogistics.billing.controller;

import com.smartlogistics.billing.dto.PaymentDtos.*;
import com.smartlogistics.billing.entity.Payment;
import com.smartlogistics.billing.service.PaymentService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class PaymentControllerTest {

    @Test
    void delegatesPublicAndAuthenticatedEndpoints() {
        PaymentService service = mock(PaymentService.class);
        PaymentController controller = new PaymentController(service);

        PublicPaymentResponse pub = new PublicPaymentResponse(
                "SL-1", Payment.Purpose.COD, Payment.PayerType.RECIPIENT,
                new BigDecimal("120.00"), "MAD", Payment.Status.PENDING, Instant.now().plusSeconds(3600), null, null, true);
        when(service.getPublicPayment("tok")).thenReturn(pub);
        when(service.listPayments("ADMIN", null)).thenReturn(List.of());

        assertThat(controller.getPublic("tok")).isEqualTo(pub);
        assertThat(controller.list("ADMIN", null)).isEmpty();
        verify(service).getPublicPayment("tok");
        verify(service).listPayments("ADMIN", null);
    }
}
