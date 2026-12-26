package com.smartlogistics.client.service;

import com.smartlogistics.client.dto.AddressValidationRequest;
import com.smartlogistics.client.dto.AddressValidationResponse;
import com.smartlogistics.client.entity.AddressValidationStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

@Service
public class AddressValidationService {

    private static final Pattern PUDO_CODE_PATTERN = Pattern.compile("^[A-Z0-9_-]{3,32}$");
    private static final Pattern MULTI_SPACE = Pattern.compile("\\s+");

    private static final Map<String, Pattern> POSTAL_PATTERNS = Map.ofEntries(
            Map.entry("MA", Pattern.compile("^\\d{5}$")),
            Map.entry("FR", Pattern.compile("^\\d{5}$")),
            Map.entry("ES", Pattern.compile("^\\d{5}$")),
            Map.entry("DE", Pattern.compile("^\\d{5}$")),
            Map.entry("IT", Pattern.compile("^\\d{5}$")),
            Map.entry("DZ", Pattern.compile("^\\d{5}$")),
            Map.entry("BE", Pattern.compile("^\\d{4}$")),
            Map.entry("CH", Pattern.compile("^\\d{4}$")),
            Map.entry("TN", Pattern.compile("^\\d{4}$")),
            Map.entry("US", Pattern.compile("^\\d{5}(-\\d{4})?$")),
            Map.entry("CA", Pattern.compile("^[A-Za-z]\\d[A-Za-z][ -]?\\d[A-Za-z]\\d$")),
            Map.entry("GB", Pattern.compile("^[A-Za-z]{1,2}\\d[A-Za-z\\d]? ?\\d[A-Za-z]{2}$"))
    );

    private final PhoneNormalizationService phoneNormalizationService;

    public AddressValidationService() {
        this(new PhoneNormalizationService());
    }

    @Autowired
    public AddressValidationService(PhoneNormalizationService phoneNormalizationService) {
        this.phoneNormalizationService = phoneNormalizationService;
    }

    public AddressValidationResponse validate(AddressValidationRequest request) {
        String street = normalizeWhitespace(request.street());
        String city = normalizeWhitespace(request.city());
        String country = normalizeWhitespace(request.country());
        String postalCode = normalizeBlankToNull(request.postalCode());
        String deliveryInstructions = normalizeBlankToNull(request.deliveryInstructions());
        String pudoCodeRaw = normalizeBlankToNull(request.pudoCode());
        String pudoCode = pudoCodeRaw != null ? pudoCodeRaw.toUpperCase(Locale.ROOT) : null;

        String countryIso = phoneNormalizationService.resolveCountryIso(country);
        List<String> warnings = new ArrayList<>();

        if (postalCode == null) {
            warnings.add("Code postal absent (adresse rurale ou non codifiée autorisée)");
        } else {
            Pattern pattern = POSTAL_PATTERNS.get(countryIso);
            if (pattern != null && !pattern.matcher(postalCode).matches()) {
                warnings.add("Format de code postal inhabituel pour le pays " + countryIso + " : " + postalCode);
            }
        }

        if (street == null || street.length() < 5) {
            warnings.add("Libellé de rue très court (moins de 5 caractères)");
        }

        Double latitude = request.latitude();
        Double longitude = request.longitude();
        if ((latitude == null) != (longitude == null)) {
            warnings.add("Coordonnées GPS incomplètes : latitude et longitude doivent être fournies ensemble");
        } else if (latitude != null && (latitude < -90.0 || latitude > 90.0 || longitude < -180.0 || longitude > 180.0)) {
            warnings.add("Coordonnées GPS hors plage valide (lat [-90, 90], lon [-180, 180])");
        }

        if (pudoCode != null && !PUDO_CODE_PATTERN.matcher(pudoCode).matches()) {
            warnings.add("Format de code PUDO inhabituel : " + pudoCode);
        }

        AddressValidationStatus status = warnings.isEmpty()
                ? AddressValidationStatus.VERIFIED
                : AddressValidationStatus.WARNING;

        return new AddressValidationResponse(
                status,
                street,
                city,
                postalCode,
                country,
                countryIso,
                latitude,
                longitude,
                deliveryInstructions,
                pudoCode,
                List.copyOf(warnings)
        );
    }

    private String normalizeWhitespace(String value) {
        if (value == null) {
            return null;
        }
        return MULTI_SPACE.matcher(value.trim()).replaceAll(" ");
    }

    private String normalizeBlankToNull(String value) {
        String normalized = normalizeWhitespace(value);
        return (normalized == null || normalized.isBlank()) ? null : normalized;
    }
}
