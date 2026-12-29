package com.smartlogistics.billing.config;

import com.smartlogistics.billing.controller.ShipmentPriceController;
import com.smartlogistics.billing.dto.CalculateRequest;
import com.smartlogistics.billing.entity.TariffRule;
import com.smartlogistics.billing.repository.TariffRuleRepository;
import com.smartlogistics.billing.service.TariffService;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BillingDataInitializerTest {

    @Test
    void seedsDefaultTariffIdempotentlyAndComputesShipmentPrice() {
        TariffRuleRepository repo = mock(TariffRuleRepository.class);
        when(repo.count()).thenReturn(0L, 1L);
        BillingDataInitializer init = new BillingDataInitializer(repo);

        init.seedDefaultTariffIfAbsent();
        init.seedDefaultTariffIfAbsent();

        ArgumentCaptor<TariffRule> captor = ArgumentCaptor.forClass(TariffRule.class);
        verify(repo, times(1)).save(captor.capture());
        TariffRule saved = captor.getValue();
        assertTrue(saved.active);
        assertEquals(0, saved.pricePerKm.signum());

        when(repo.findByActiveTrue()).thenReturn(List.of(saved));
        ShipmentPriceController controller = new ShipmentPriceController(repo, new TariffService());
        BigDecimal price = controller.price(new CalculateRequest(
                new BigDecimal("5.0"), new BigDecimal("0.04"), BigDecimal.ZERO, "EXPRESS"));
        assertNotNull(price);
        assertTrue(price.signum() > 0);
    }
}
