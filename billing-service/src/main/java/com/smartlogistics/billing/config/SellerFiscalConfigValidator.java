package com.smartlogistics.billing.config;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("prod")
public class SellerFiscalConfigValidator {

    private final String sellerIce;
    private final String sellerIf;
    private final String sellerRc;

    public SellerFiscalConfigValidator(
            @Value("${billing.seller.ice:}") String sellerIce,
            @Value("${billing.seller.if:}") String sellerIf,
            @Value("${billing.seller.rc:}") String sellerRc) {
        this.sellerIce = sellerIce;
        this.sellerIf = sellerIf;
        this.sellerRc = sellerRc;
    }

    @PostConstruct
    public void validate() {
        if (sellerIce == null || !sellerIce.trim().matches("\\d{15}")) {
            throw new IllegalStateException(
                    "Configuration fiscale invalide en production : BILLING_SELLER_ICE doit contenir exactement 15 chiffres.");
        }
        if (sellerIf == null || sellerIf.isBlank()) {
            throw new IllegalStateException(
                    "Configuration fiscale invalide en production : BILLING_SELLER_IF est obligatoire.");
        }
        if (sellerRc == null || sellerRc.isBlank()) {
            throw new IllegalStateException(
                    "Configuration fiscale invalide en production : BILLING_SELLER_RC est obligatoire.");
        }
    }
}
