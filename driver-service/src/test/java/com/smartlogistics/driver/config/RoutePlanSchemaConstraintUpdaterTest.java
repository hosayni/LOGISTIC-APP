package com.smartlogistics.driver.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RoutePlanSchemaConstraintUpdaterTest {

    @Mock
    private DataSource dataSource;

    @Mock
    private Connection connection;

    @Mock
    private DatabaseMetaData metaData;

    @Mock
    private JdbcTemplate jdbcTemplate;

    @InjectMocks
    private RoutePlanSchemaConstraintUpdater updater;

    @Test
    void run_onPostgreSql_updatesConstraint() throws Exception {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.getMetaData()).thenReturn(metaData);
        when(metaData.getDatabaseProductName()).thenReturn("PostgreSQL");

        updater.run();

        verify(jdbcTemplate).execute(RoutePlanSchemaConstraintUpdater.DROP_CONSTRAINT_SQL);
        verify(jdbcTemplate).execute(RoutePlanSchemaConstraintUpdater.ADD_CONSTRAINT_SQL);
    }

    @Test
    void run_onH2_skipsConstraintUpdate() throws Exception {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.getMetaData()).thenReturn(metaData);
        when(metaData.getDatabaseProductName()).thenReturn("H2");

        updater.run();

        verify(jdbcTemplate, never()).execute(RoutePlanSchemaConstraintUpdater.DROP_CONSTRAINT_SQL);
        verify(jdbcTemplate, never()).execute(RoutePlanSchemaConstraintUpdater.ADD_CONSTRAINT_SQL);
    }
}
