package com.smartlogistics.client.service;

import com.google.i18n.phonenumbers.NumberParseException;
import com.google.i18n.phonenumbers.PhoneNumberUtil;
import com.google.i18n.phonenumbers.Phonenumber.PhoneNumber;
import com.smartlogistics.client.exception.BusinessRuleException;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class PhoneNormalizationService {

    public static final String DEFAULT_COUNTRY_ISO = "MA";

    private static final Map<String, String> COUNTRY_NAME_TO_ISO = Map.ofEntries(
            Map.entry("maroc", "MA"),
            Map.entry("morocco", "MA"),
            Map.entry("france", "FR"),
            Map.entry("espagne", "ES"),
            Map.entry("spain", "ES"),
            Map.entry("belgique", "BE"),
            Map.entry("belgium", "BE"),
            Map.entry("suisse", "CH"),
            Map.entry("switzerland", "CH"),
            Map.entry("allemagne", "DE"),
            Map.entry("germany", "DE"),
            Map.entry("italie", "IT"),
            Map.entry("italy", "IT"),
            Map.entry("royaume-uni", "GB"),
            Map.entry("united kingdom", "GB"),
            Map.entry("uk", "GB"),
            Map.entry("etats-unis", "US"),
            Map.entry("united states", "US"),
            Map.entry("usa", "US"),
            Map.entry("canada", "CA"),
            Map.entry("tunisie", "TN"),
            Map.entry("tunisia", "TN"),
            Map.entry("algerie", "DZ"),
            Map.entry("algeria", "DZ"),
            Map.entry("senegal", "SN"),
            Map.entry("portugal", "PT"),
            Map.entry("pays-bas", "NL"),
            Map.entry("netherlands", "NL")
    );

    private final PhoneNumberUtil phoneNumberUtil;
    private final Set<String> supportedRegions;

    public PhoneNormalizationService() {
        this.phoneNumberUtil = PhoneNumberUtil.getInstance();
        this.supportedRegions = this.phoneNumberUtil.getSupportedRegions();
    }

    public NormalizedPhone normalize(String rawPhone) {
        return normalize(rawPhone, DEFAULT_COUNTRY_ISO);
    }

    public NormalizedPhone normalize(String rawPhone, String countryOrIso) {
        if (rawPhone == null || rawPhone.isBlank()) {
            throw new BusinessRuleException("Le numéro de téléphone est obligatoire");
        }

        String defaultRegion = resolveCountryIso(countryOrIso);
        String candidate = rawPhone.trim();

        PhoneNumber parsed;
        try {
            parsed = phoneNumberUtil.parse(candidate, defaultRegion);
        } catch (NumberParseException ex) {
            throw new BusinessRuleException("Numéro de téléphone invalide : " + candidate);
        }

        if (!phoneNumberUtil.isValidNumber(parsed)) {
            throw new BusinessRuleException("Numéro de téléphone invalide pour la région " + defaultRegion + " : " + candidate);
        }

        String e164 = phoneNumberUtil.format(parsed, PhoneNumberUtil.PhoneNumberFormat.E164);
        String regionIso = phoneNumberUtil.getRegionCodeForNumber(parsed);
        if (regionIso == null || regionIso.isBlank() || "ZZ".equals(regionIso)) {
            regionIso = defaultRegion;
        }
        return new NormalizedPhone(e164, regionIso);
    }

    public String resolveCountryIso(String countryOrIso) {
        if (countryOrIso == null || countryOrIso.isBlank()) {
            return DEFAULT_COUNTRY_ISO;
        }

        String trimmed = countryOrIso.trim();
        String upper = trimmed.toUpperCase(Locale.ROOT);
        if (upper.length() == 2 && supportedRegions.contains(upper)) {
            return upper;
        }

        String normalizedName = stripAccents(trimmed).toLowerCase(Locale.ROOT);
        String mapped = COUNTRY_NAME_TO_ISO.get(normalizedName);
        if (mapped != null) {
            return mapped;
        }

        for (String iso : Locale.getISOCountries()) {
            Locale locale = new Locale("", iso);
            String frName = stripAccents(locale.getDisplayCountry(Locale.FRENCH)).toLowerCase(Locale.ROOT);
            String enName = stripAccents(locale.getDisplayCountry(Locale.ENGLISH)).toLowerCase(Locale.ROOT);
            if (normalizedName.equals(frName) || normalizedName.equals(enName)) {
                return supportedRegions.contains(iso) ? iso : DEFAULT_COUNTRY_ISO;
            }
        }

        return DEFAULT_COUNTRY_ISO;
    }

    private String stripAccents(String input) {
        String decomposed = Normalizer.normalize(input, Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
    }

    public record NormalizedPhone(String phoneE164, String countryIso) {
    }
}
