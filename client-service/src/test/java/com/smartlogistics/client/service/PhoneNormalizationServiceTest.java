package com.smartlogistics.client.service;

import com.smartlogistics.client.exception.BusinessRuleException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PhoneNormalizationServiceTest {

    private final PhoneNormalizationService service = new PhoneNormalizationService();

    @Test
    void normalizeShouldConvertMoroccanLocalNumbersWithDefaultCountry() {
        PhoneNormalizationService.NormalizedPhone mobile = service.normalize("06 12 34 56 78");
        assertThat(mobile.phoneE164()).isEqualTo("+212612345678");
        assertThat(mobile.countryIso()).isEqualTo("MA");

        PhoneNormalizationService.NormalizedPhone compact = service.normalize("0612345678");
        assertThat(compact.phoneE164()).isEqualTo("+212612345678");
        assertThat(compact.countryIso()).isEqualTo("MA");

        PhoneNormalizationService.NormalizedPhone landline = service.normalize("0522112233");
        assertThat(landline.phoneE164()).isEqualTo("+212522112233");
        assertThat(landline.countryIso()).isEqualTo("MA");
    }

    @Test
    void normalizeShouldFormatInternationalMoroccanNumber() {
        PhoneNormalizationService.NormalizedPhone result = service.normalize("+212 6 00 11 22 33");
        assertThat(result.phoneE164()).isEqualTo("+212600112233");
        assertThat(result.countryIso()).isEqualTo("MA");
    }

    @Test
    void normalizeShouldResolveCountryNameAndIsoCode() {
        PhoneNormalizationService.NormalizedPhone fromName = service.normalize("06 12 34 56 78", "France");
        assertThat(fromName.phoneE164()).isEqualTo("+33612345678");
        assertThat(fromName.countryIso()).isEqualTo("FR");

        PhoneNormalizationService.NormalizedPhone fromIso = service.normalize("06 12 34 56 78", "FR");
        assertThat(fromIso.phoneE164()).isEqualTo("+33612345678");
        assertThat(fromIso.countryIso()).isEqualTo("FR");

        PhoneNormalizationService.NormalizedPhone moroccanFromName = service.normalize("0612345678", "Maroc");
        assertThat(moroccanFromName.phoneE164()).isEqualTo("+212612345678");
        assertThat(moroccanFromName.countryIso()).isEqualTo("MA");
    }

    @Test
    void normalizeShouldPreferInternationalPrefixOverDefaultCountry() {
        PhoneNormalizationService.NormalizedPhone result = service.normalize("+33612345678", "MA");
        assertThat(result.phoneE164()).isEqualTo("+33612345678");
        assertThat(result.countryIso()).isEqualTo("FR");
    }

    @Test
    void resolveCountryIsoShouldFallbackToDefaultMorocco() {
        assertThat(service.resolveCountryIso(null)).isEqualTo("MA");
        assertThat(service.resolveCountryIso("   ")).isEqualTo("MA");
        assertThat(service.resolveCountryIso("Pays Inconnu")).isEqualTo("MA");
        assertThat(service.resolveCountryIso("Algérie")).isEqualTo("DZ");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "abc", "123", "0612", "+212999", "06123456789012345"})
    void normalizeShouldRejectInvalidNumbersWithBusinessRuleException(String invalidPhone) {
        assertThatThrownBy(() -> service.normalize(invalidPhone, "MA"))
                .isInstanceOf(BusinessRuleException.class);
    }
}
