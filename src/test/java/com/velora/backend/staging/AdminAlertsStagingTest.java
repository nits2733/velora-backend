package com.velora.backend.staging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.velora.backend.entity.user.Role;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static com.velora.backend.controller.common.WebLayerSupport.as;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Opt-in (localhost Postgres only): the admin Notifications flow end to end - decline, reassignment pool, alerts, summary. */
@EnabledIfEnvironmentVariable(named = "VELORA_STAGING_PG_URL", matches = "jdbc:postgresql://(localhost|127\\.0\\.0\\.1)[:/].*")
@SpringBootTest(properties = {
        "spring.datasource.url=${VELORA_STAGING_PG_URL}",
        "spring.datasource.username=${VELORA_STAGING_PG_USER:postgres}",
        "spring.datasource.password=${VELORA_STAGING_PG_PASSWORD:staging}",
        "app.media-cleanup.enabled=false"})
@AutoConfigureMockMvc
@ActiveProfiles("local")
class AdminAlertsStagingTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;

    private long user(String name, String role) {
        return jdbc.queryForObject("insert into users (email, password_hash, full_name, role) values (?, 'x', ?, ?) returning id",
                Long.class, UUID.randomUUID() + "@t.com", name, role);
    }

    // created_at/updated_at are timestamp WITHOUT time zone and the app (hibernate.jdbc.time_zone=UTC) reads them as UTC:
    // raw SQL must write UTC wall-clock whatever the JVM/session timezone is.
    private long booking(long customer, boolean urgent, String minutesAgo) {
        return jdbc.queryForObject("""
                insert into bookings (customer_id, request_type, scheduled_at, status, urgent, created_at, updated_at)
                values (?, 'INDIVIDUAL_SERVICE', now() + interval '1 day', 'PENDING_ASSIGNMENT', ?, (now() at time zone 'UTC') - (?::text || ' minutes')::interval, (now() at time zone 'UTC'))
                returning id""", Long.class, customer, urgent, minutesAgo);
    }

    private JsonNode body(org.springframework.test.web.servlet.ResultActions r) throws Exception {
        return json.readTree(r.andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    @Test
    void declineCancellationUrgencyAndSummaryOnRealPostgres() throws Exception {
        long adminId = jdbc.queryForObject("select min(id) from users where role = 'ADMIN'", Long.class);
        var admin = as(adminId, Role.ADMIN);
        long customerId = user("Rohan Test", "CUSTOMER");
        long proId = user("Vikram Test", "PROFESSIONAL");
        var customer = as(customerId, Role.CUSTOMER);
        long baselinePending = body(mvc.perform(get("/api/notifications/summary").with(admin))).get("pendingReassignments").asLong();
        long baselineUrgent = body(mvc.perform(get("/api/notifications/summary").with(admin))).get("urgentAwaitingAssignment").asLong();

        long urgentId = booking(customerId, true, "45");     // 45 minutes old: past the 30 minute window
        long normalId = booking(customerId, false, "5");

        JsonNode summary = body(mvc.perform(get("/api/notifications/summary").param("zone", "Asia/Kolkata").with(admin)));
        assertThat(summary.get("urgentAwaitingAssignment").asLong()).isEqualTo(baselineUrgent + 1);
        assertThat(summary.get("urgentOverdue").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(summary.get("urgentSlaMinutes").asLong()).isEqualTo(30);

        // assign, then the admin records that the professional declined
        mvc.perform(patch("/api/bookings/" + normalId + "/assign").with(admin).contentType("application/json")
                .content("{\"professionalId\":" + proId + "}")).andExpect(status().isOk());
        JsonNode freed = body(mvc.perform(post("/api/bookings/" + normalId + "/assignment-declines").with(admin)
                .contentType("application/json").content("{\"reason\":\"Extended job at Whitefield site\"}")));
        assertThat(freed.get("status").asText()).isEqualTo("PENDING_ASSIGNMENT");
        assertThat(freed.path("professionalId").isMissingNode() || freed.path("professionalId").isNull()).isTrue();

        JsonNode history = body(mvc.perform(get("/api/bookings/" + normalId + "/assignment-declines").with(admin)));
        assertThat(history).hasSize(1);
        assertThat(history.get(0).get("professionalName").asText()).isEqualTo("Vikram Test");
        assertThat(history.get(0).get("reason").asText()).isEqualTo("Extended job at Whitefield site");
        mvc.perform(get("/api/bookings/" + normalId + "/assignment-declines").with(customer)).andExpect(status().isForbidden());

        assertThat(body(mvc.perform(get("/api/notifications/summary").with(admin))).get("pendingReassignments").asLong())
                .isEqualTo(baselinePending + 1);

        // the decline alert reaches the admin with the reason; filters + enriched fields work on Postgres
        JsonNode declined = body(mvc.perform(get("/api/notifications").param("type", "ASSIGNMENT_DECLINED").with(admin)));
        JsonNode row = declined.get("content").get(0);
        assertThat(row.get("declineReason").asText()).isEqualTo("Extended job at Whitefield site");
        assertThat(row.get("bookingRef").asText()).isEqualTo("GRV-" + normalId);
        assertThat(row.get("bookingStatus").asText()).isEqualTo("PENDING_ASSIGNMENT");
        // nobody but admins heard about it
        assertThat(jdbc.queryForObject("select count(*) from notifications where type = 'ASSIGNMENT_DECLINED' and recipient_id in (?, ?)",
                Long.class, customerId, proId)).isZero();

        // assigning again takes it out of the reassignment pool
        mvc.perform(patch("/api/bookings/" + normalId + "/assign").with(admin).contentType("application/json")
                .content("{\"professionalId\":" + proId + "}")).andExpect(status().isOk());
        assertThat(body(mvc.perform(get("/api/notifications/summary").with(admin))).get("pendingReassignments").asLong())
                .isEqualTo(baselinePending);

        // urgent filter: only alerts about urgent bookings (the urgent booking has no new-request alert here, so seed one)
        jdbc.update("insert into notifications (recipient_id, type, title, body, related_booking_id) values (?, 'BOOKING_NEW_REQUEST', 'Urgent request to assign', 'b', ?)", adminId, urgentId);
        JsonNode urgentFeed = body(mvc.perform(get("/api/notifications").param("urgent", "true").with(admin)));
        assertThat(urgentFeed.get("content")).anySatisfy(n -> {
            assertThat(n.get("relatedBookingId").asLong()).isEqualTo(urgentId);
            assertThat(n.get("urgent").asBoolean()).isTrue();
            assertThat(n.get("slaDueAt").isNull()).isFalse();
        });
        assertThat(urgentFeed.get("content")).allSatisfy(n -> assertThat(n.get("urgent").asBoolean()).isTrue());

        // a customer cancelling alerts the admin; counted for today in the zone
        long before = body(mvc.perform(get("/api/notifications/summary").param("zone", "Asia/Kolkata").with(admin))).get("cancellationsToday").asLong();
        mvc.perform(patch("/api/bookings/" + urgentId + "/cancel").with(customer).contentType("application/json")
                .content("{\"reason\":\"Fixed it myself\"}")).andExpect(status().isOk());
        assertThat(body(mvc.perform(get("/api/notifications/summary").param("zone", "Asia/Kolkata").with(admin))).get("cancellationsToday").asLong())
                .isEqualTo(before + 1);
        JsonNode cancelled = body(mvc.perform(get("/api/notifications").param("type", "BOOKING_CANCELLED").with(admin)));
        assertThat(cancelled.get("content").get(0).get("body").asText()).contains("Rohan Test").contains("Fixed it myself");
    }
}
