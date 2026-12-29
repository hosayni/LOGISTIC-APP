package com.smartlogistics.driver.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;

/**
 * Ensures PostgreSQL check constraint on route_plans.status includes COMPLETED
 * on pre-existing databases created before that enum value was introduced.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RoutePlanSchemaConstraintUpdater implements CommandLineRunner {

    static final String DROP_CONSTRAINT_SQL =
            "ALTER TABLE route_plans DROP CONSTRAINT IF EXISTS route_plans_status_check";
    static final String ADD_CONSTRAINT_SQL =
            "ALTER TABLE route_plans ADD CONSTRAINT route_plans_status_check "
                    + "CHECK (status IN ('PENDING','SOLVING','OPTIMIZED','DISPATCHED','COMPLETED'))";

    private final DataSource dataSource;
    private final JdbcTemplate jdbcTemplate;

    @Override
    public void run(String... args) {
        try (Connection connection = dataSource.getConnection()) {
            String product = connection.getMetaData().getDatabaseProductName();
            if (product == null || !product.toLowerCase().contains("postgresql")) {
                return;
            }
            jdbcTemplate.execute(DROP_CONSTRAINT_SQL);
            jdbcTemplate.execute(ADD_CONSTRAINT_SQL);
            log.info("Contrainte route_plans_status_check synchronisée (inclut COMPLETED)");
        } catch (Exception ex) {
            log.warn("Impossible de synchroniser la contrainte route_plans_status_check : {}", ex.getMessage());
        }
    }
}
