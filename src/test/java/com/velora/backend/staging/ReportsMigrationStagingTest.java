package com.velora.backend.staging;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Opt-in, DESTRUCTIVE (drops the public schema), localhost PostgreSQL only: applies Flyway up to V39, seeds legacy
 * bookings, applies V40 and checks the city and cancellation backfill and the new indexes.
 */
@EnabledIfEnvironmentVariable(named = "VELORA_STAGING_PG_URL", matches = "jdbc:postgresql://(localhost|127\\.0\\.0\\.1)[:/].*")
class ReportsMigrationStagingTest {

    private static final String URL = System.getenv("VELORA_STAGING_PG_URL");
    private static final String USER = System.getenv().getOrDefault("VELORA_STAGING_PG_USER", "postgres");
    private static final String PASSWORD = System.getenv().getOrDefault("VELORA_STAGING_PG_PASSWORD", "staging");

    private static final String SEED = """
        INSERT INTO users (id, email, password_hash, full_name, role, auth_provider)
          VALUES (9300, 'rpt-c@example.test', 'x', 'Rpt Customer', 'CUSTOMER', 'LOCAL');
        INSERT INTO bookings (id, customer_id, request_type, scheduled_at, status, location, urgent, created_at, updated_at) VALUES
          (9401, 9300, 'INDIVIDUAL_SERVICE', now(), 'PENDING_ASSIGNMENT', '12 MG Road, Indiranagar, BANGALORE 560038', false, now(), now()),
          (9402, 9300, 'INDIVIDUAL_SERVICE', now(), 'PENDING_ASSIGNMENT', 'Vashi, Navi Mumbai',                          false, now(), now()),
          (9403, 9300, 'INDIVIDUAL_SERVICE', now(), 'PENDING_ASSIGNMENT', 'Sector 62, Noida',                            false, now(), now()),
          (9404, 9300, 'INDIVIDUAL_SERVICE', now(), 'PENDING_ASSIGNMENT', 'Plot 4, Main Street',                         false, now(), now()),
          (9405, 9300, 'INDIVIDUAL_SERVICE', now(), 'PENDING_ASSIGNMENT', NULL,                                          false, now(), now()),
          (9406, 9300, 'INDIVIDUAL_SERVICE', now(), 'CANCELLED',          'Pune',                                        false, now(), now()),
          (9407, 9300, 'INDIVIDUAL_SERVICE', now(), 'CANCELLED',          'Pune',                                        false, now(), now());
        INSERT INTO booking_timeline_events (booking_id, event_type, to_status, note) VALUES
          (9406, 'CANCELLED', 'CANCELLED', 'Booking cancelled'),
          (9407, 'CANCELLED', 'CANCELLED', 'Cancelled by Velora');
        """;

    @Test
    void v40BackfillsCityAndCancellationDataAndAddsTheIndexes() throws Exception {
        try (Connection c = DriverManager.getConnection(URL, USER, PASSWORD); Statement s = c.createStatement()) {
            s.execute("DROP SCHEMA public CASCADE; CREATE SCHEMA public;");
        }
        Flyway.configure().dataSource(URL, USER, PASSWORD).locations("classpath:db/migration").target("39").load().migrate();
        try (Connection c = DriverManager.getConnection(URL, USER, PASSWORD); Statement s = c.createStatement()) {
            s.execute(SEED);
        }
        Flyway.configure().dataSource(URL, USER, PASSWORD).locations("classpath:db/migration").load().migrate();

        Map<Long, String> city = new HashMap<>();
        Map<Long, String> code = new HashMap<>();
        Map<Long, String> by = new HashMap<>();
        try (Connection c = DriverManager.getConnection(URL, USER, PASSWORD); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT id, city, cancellation_reason_code, cancelled_by FROM bookings WHERE id BETWEEN 9401 AND 9407")) {
            while (rs.next()) {
                city.put(rs.getLong(1), rs.getString(2));
                code.put(rs.getLong(1), rs.getString(3));
                by.put(rs.getLong(1), rs.getString(4));
            }
        }
        assertThat(city.get(9401L)).isEqualTo("Bengaluru");
        assertThat(city.get(9402L)).isEqualTo("Mumbai");                 // "Navi Mumbai" is Mumbai
        assertThat(city.get(9403L)).isEqualTo("Delhi NCR");
        assertThat(city.get(9404L)).isNull();                            // unrecognised: left for "Unknown"
        assertThat(city.get(9405L)).isNull();
        assertThat(city.get(9406L)).isEqualTo("Pune");
        assertThat(code.get(9401L)).isNull();                            // not cancelled: no code
        assertThat(code.get(9406L)).isEqualTo("UNKNOWN");
        assertThat(by.get(9406L)).isEqualTo("CUSTOMER");
        assertThat(by.get(9407L)).isEqualTo("ADMIN");                    // "Cancelled by Velora" on the timeline
        assertThat(by.get(9401L)).isNull();

        try (Connection c = DriverManager.getConnection(URL, USER, PASSWORD); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT count(*) FROM pg_indexes WHERE indexname IN "
                     + "('idx_bookings_created_at','idx_booking_timeline_events_type_created','idx_quotations_created_at')")) {
            rs.next();
            assertThat(rs.getInt(1)).isEqualTo(3);
        }
    }
}
