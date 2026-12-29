package com.smartlogistics.shipment.service;

import com.smartlogistics.shipment.entity.*;
import java.time.LocalDate;
import java.util.Set;

public final class DispatchRules {
    private DispatchRules() {}

    public static String retryBlock(Shipment sh, LocalDate today) {
        if (sh.getStatus() != ShipmentStatus.FAILED) return null;
        if ("INVALID_ADDRESS".equals(sh.getReviewReason())) return "Adresse à corriger";
        if ("DAMAGED".equals(sh.getReviewReason())) return "Colis à contrôler";
        if (sh.getRetryOn() == null) return "Date de reprise à confirmer";
        if (sh.getRetryOn().isAfter(today)) return "Reprise le " + sh.getRetryOn();
        if (sh.getRoutePlanId() != null && sh.getParcels().stream()
                .anyMatch(p -> !"RECEIVE".equals(p.getLastOperation())))
            return "Scanner le retour au dépôt";
        return null;
    }

    public static String block(Shipment sh, String origin, LocalDate today) {
        if (!Set.of(ShipmentStatus.CREATED, ShipmentStatus.FAILED, ShipmentStatus.AT_HUB).contains(sh.getStatus())
                || sh.getParcels().isEmpty()) return "Expédition indisponible";
        for (Parcel p : sh.getParcels()) {
            if (p.getAnomaly() != null) return "Écart sur PCL-" + p.getId();
            if (p.getCurrentHub() != null && origin != null && !origin.equals(p.getCurrentHub()))
                return "Colis au centre " + p.getCurrentHub();
            if (p.getWeightKg() == null || !(p.getWeightKg() > 0)
                    || p.getVolumeM3() == null || !(p.getVolumeM3() > 0)) return "Poids ou volume manquant";
        }
        return retryBlock(sh, today);
    }
}
