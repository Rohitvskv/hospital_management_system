package com.kdei.hmsb;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class PostgresMigrationTest extends PostgresTestSupport {
    @Test
    void emptyDatabaseMigratesAndUpgradePreservesExistingRows() {
        String schema = schema();
        Flyway.configure().dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .schemas(schema).defaultSchema(schema).target("1").cleanDisabled(true).load().migrate();
        JdbcTemplate jdbc = jdbc(schema);
        jdbc.update("INSERT INTO users(name,email,password) VALUES ('Preserved','preserved@example.test','test-only-hash')");
        Flyway flyway = migrations(schema);
        flyway.migrate();
        assertEquals("2", flyway.info().current().getVersion().toString());
        assertEquals(1L, jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE email='preserved@example.test' AND credentials_version=0", Long.class));
        flyway.validate();
        assertEquals(0, flyway.migrate().migrationsExecuted);
    }

    @Test
    void failedMigrationRollsBackItsDdlAndLeavesAppliedHistoryIntact() {
        String schema = schema();
        migrations(schema).migrate();
        Flyway broken = Flyway.configure().dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .schemas(schema).defaultSchema(schema).cleanDisabled(true)
                .locations("classpath:db/migration", "classpath:db/failure").load();
        assertThrows(FlywayException.class, broken::migrate);
        assertNull(jdbc(schema).queryForObject("SELECT to_regclass(?)", String.class, schema + ".migration_rollback_probe"));
        assertEquals("2", migrations(schema).info().current().getVersion().toString());
        migrations(schema).validate();
    }

    @Test
    void databaseRejectsNegativeStockAndCaseDuplicateAccounts() {
        String schema = schema();
        migrations(schema).migrate();
        JdbcTemplate jdbc = jdbc(schema);
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("INSERT INTO medicine_stock(medicine_name,quantity) VALUES ('Invalid',-1)"));
        jdbc.update("INSERT INTO users(name,email,password) VALUES ('One','case@example.test','test-only-hash')");
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("INSERT INTO users(name,email,password) VALUES ('Two','CASE@example.test','test-only-hash')"));
    }

    @Test
    void databaseExcludesDoubleBookingAndAllowsRebookingAfterCancellation() {
        String schema = schema();
        migrations(schema).migrate();
        JdbcTemplate jdbc = jdbc(schema);
        Long patient = jdbc.queryForObject("INSERT INTO users(name,email,password) VALUES ('Patient','patient@example.test','test-only-hash') RETURNING id", Long.class);
        Long doctor = jdbc.queryForObject("INSERT INTO doctors(name,email) VALUES ('Doctor','doctor@example.test') RETURNING id", Long.class);
        jdbc.update("INSERT INTO appointments(patient_id,doctor_id,date,slot,status) VALUES (?,?,'2099-01-01','10:00','SCHEDULED')", patient, doctor);
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("INSERT INTO appointments(patient_id,doctor_id,date,slot,status) VALUES (?,?,'2099-01-01','10:00','SCHEDULED')", patient, doctor));
        jdbc.update("UPDATE appointments SET status='CANCELLED'");
        jdbc.update("INSERT INTO appointments(patient_id,doctor_id,date,slot,status) VALUES (?,?,'2099-01-01','10:00','SCHEDULED')", patient, doctor);
        assertEquals(2L, jdbc.queryForObject("SELECT COUNT(*) FROM appointments", Long.class));
    }

    private Flyway migrations(String schema) {
        return Flyway.configure().dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .schemas(schema).defaultSchema(schema).cleanDisabled(true).load();
    }
    private JdbcTemplate jdbc(String schema) {
        String url = POSTGRES.getJdbcUrl();
        return new JdbcTemplate(new DriverManagerDataSource(url + (url.contains("?") ? "&" : "?")
                + "currentSchema=" + schema, POSTGRES.getUsername(), POSTGRES.getPassword()));
    }
    private String schema() { return "migration_" + UUID.randomUUID().toString().replace("-", ""); }
}
