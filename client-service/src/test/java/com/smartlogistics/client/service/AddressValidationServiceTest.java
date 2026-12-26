package com.smartlogistics.client.service;

import com.smartlogistics.client.dto.AddressValidationRequest;
import com.smartlogistics.client.dto.AddressValidationResponse;
import com.smartlogistics.client.entity.AddressValidationStatus;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AddressValidationServiceTest {

    private final AddressValidationService service = new AddressValidationService();

    @Test
    void validateShouldReturnVerifiedForCompleteUrbanMoroccanAddress() {
        AddressValidationRequest request = new AddressValidationRequest(
                "  12   Boulevard Zerktouni ",
                " Casablanca ",
                " 20000 ",
                " Maroc ",
                33.589886,
                -7.603869,
                " Sonner à l'interphone ",
                " pudo-ma-01 "
        );

        AddressValidationResponse response = service.validate(request);

        assertThat(response.validationStatus()).isEqualTo(AddressValidationStatus.VERIFIED);
        assertThat(response.warnings()).isEmpty();
        assertThat(response.normalizedStreet()).isEqualTo("12 Boulevard Zerktouni");
        assertThat(response.normalizedCity()).isEqualTo("Casablanca");
        assertThat(response.normalizedPostalCode()).isEqualTo("20000");
        assertThat(response.normalizedCountry()).isEqualTo("Maroc");
        assertThat(response.countryIso()).isEqualTo("MA");
        assertThat(response.deliveryInstructions()).isEqualTo("Sonner à l'interphone");
        assertThat(response.pudoCode()).isEqualTo("PUDO-MA-01");
    }

    @Test
    void validateShouldAllowRuralAddressWithoutPostalCodeWithWarning() {
        AddressValidationRequest nullPostal = new AddressValidationRequest(
                "Douar Ait Ali, Route de la Vallée",
                "Ouarzazate",
                null,
                "Maroc",
                30.9189,
                -6.8934,
                "Près de la mosquée",
                null
        );

        AddressValidationResponse nullResponse = service.validate(nullPostal);
        assertThat(nullResponse.validationStatus()).isEqualTo(AddressValidationStatus.WARNING);
        assertThat(nullResponse.normalizedPostalCode()).isNull();
        assertThat(nullResponse.warnings())
                .anyMatch(w -> w.toLowerCase().contains("code postal absent"));

        AddressValidationRequest blankPostal = new AddressValidationRequest(
                "Douar Ait Ali, Route de la Vallée",
                "Ouarzazate",
                "   ",
                "Maroc",
                null,
                null,
                null,
                "   "
        );

        AddressValidationResponse blankResponse = service.validate(blankPostal);
        assertThat(blankResponse.validationStatus()).isEqualTo(AddressValidationStatus.WARNING);
        assertThat(blankResponse.normalizedPostalCode()).isNull();
        assertThat(blankResponse.pudoCode()).isNull();
    }

    @Test
    void validateShouldEmitWarningsForUnusualPostalGpsAndPudo() {
        AddressValidationRequest request = new AddressValidationRequest(
                "Rue",
                "Casablanca",
                "ABC",
                "MA",
                95.0,
                -7.6,
                null,
                "bad pudo!"
        );

        AddressValidationResponse response = service.validate(request);

        assertThat(response.validationStatus()).isEqualTo(AddressValidationStatus.WARNING);
        assertThat(response.warnings()).hasSizeGreaterThanOrEqualTo(4);
        assertThat(response.pudoCode()).isEqualTo("BAD PUDO!");
    }

    @Test
    void validateShouldWarnWhenOnlyOneGpsCoordinateIsProvided() {
        AddressValidationRequest request = new AddressValidationRequest(
                "45 Avenue Hassan II",
                "Rabat",
                "10000",
                "Maroc",
                34.0209,
                null,
                null,
                null
        );

        AddressValidationResponse response = service.validate(request);

        assertThat(response.validationStatus()).isEqualTo(AddressValidationStatus.WARNING);
        assertThat(response.warnings())
                .anyMatch(w -> w.toLowerCase().contains("gps"));
    }
}
