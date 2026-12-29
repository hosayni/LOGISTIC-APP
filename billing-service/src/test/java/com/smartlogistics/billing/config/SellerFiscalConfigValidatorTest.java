package com.smartlogistics.billing.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SellerFiscalConfigValidatorTest {

    @Test
    void shouldFailFastWhenIceIsMissingOrInvalid() {
        assertThatThrownBy(() -> new SellerFiscalConfigValidator("", "12345678", "RC-1").validate())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("BILLING_SELLER_ICE");

        assertThatThrownBy(() -> new SellerFiscalConfigValidator("12345", "12345678", "RC-1").validate())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("15 chiffres");
    }

    @Test
    void shouldFailFastWhenIfOrRcMissing() {
        assertThatThrownBy(() -> new SellerFiscalConfigValidator("001234567000089", "", "RC-1").validate())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("BILLING_SELLER_IF");

        assertThatThrownBy(() -> new SellerFiscalConfigValidator("001234567000089", "12345678", "   ").validate())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("BILLING_SELLER_RC");
    }

    @Test
    void shouldPassWhenAllFiscalIdentifiersAreValid() {
        assertThatCode(() -> new SellerFiscalConfigValidator("001234567000089", "12345678", "RC-CASA-2026-001").validate())
                .doesNotThrowAnyException();
    }
}
