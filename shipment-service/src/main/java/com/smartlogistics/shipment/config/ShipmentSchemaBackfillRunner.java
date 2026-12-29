package com.smartlogistics.shipment.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ShipmentSchemaBackfillRunner implements ApplicationRunner {

    private final JdbcTemplate jdbcTemplate;

    @Override
    public void run(ApplicationArguments args) {
        try {
            int updatedShipments = jdbcTemplate.update(
                    "UPDATE shipments SET payment_mode = 'PREPAID' WHERE payment_mode IS NULL");
            int updatedParcels = jdbcTemplate.update(
                    "UPDATE parcels SET volumetric_divisor = 5000 WHERE volumetric_divisor IS NULL");
            if (updatedShipments > 0 || updatedParcels > 0) {
                log.info("Backfill V2 effectué (shipments={}, parcels={})", updatedShipments, updatedParcels);
            }
        } catch (Exception ex) {
            log.warn("Backfill schéma V2 ignoré : {}", ex.getMessage());
        }
    }
}
