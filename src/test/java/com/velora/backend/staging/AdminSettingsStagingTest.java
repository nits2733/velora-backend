package com.velora.backend.staging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.velora.backend.entity.user.Role;
import com.velora.backend.service.notification.UrgentSlaAlertService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.util.UUID;

import static com.velora.backend.controller.common.WebLayerSupport.as;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Opt-in (localhost Postgres only): V41 against the entities (ddl validate), audit log, preferences, SLA sweep, status. */
@EnabledIfEnvironmentVariable(named = "VELORA_STAGING_PG_URL", matches = "jdbc:postgresql://(localhost|127\\.0\\.0\\.1)[:/].*")
@SpringBootTest(properties = {
        "spring.datasource.url=${VELORA_STAGING_PG_URL}",
        "spring.datasource.username=${VELORA_STAGING_PG_USER:postgres}",
        "spring.datasource.password=${VELORA_STAGING_PG_PASSWORD:staging}",
        "app.media-cleanup.enabled=false",
        "app.notifications.sla-alerts-enabled=false"})
@AutoConfigureMockMvc
@ActiveProfiles("local")
class AdminSettingsStagingTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired UrgentSlaAlertService slaAlerts;

    private long user(String name, String role) {
        return jdbc.queryForObject("insert into users (email, password_hash, full_name, role) values (?, 'x', ?, ?) returning id",
                Long.class, UUID.randomUUID() + "@t.com", name, role);
    }

    // timestamp WITHOUT time zone columns are read as UTC by the app: write UTC wall-clock whatever the session timezone is.
    private long overdueUrgentBooking(long customer) {
        return jdbc.queryForObject("""
                insert into bookings (customer_id, request_type, scheduled_at, status, urgent, created_at, updated_at)
                values (?, 'INDIVIDUAL_SERVICE', now() + interval '1 day', 'PENDING_ASSIGNMENT', true, (now() at time zone 'UTC') - interval '90 minutes', (now() at time zone 'UTC'))
                returning id""", Long.class, customer);
    }

    private JsonNode body(ResultActions r) throws Exception {
        return json.readTree(r.andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private long slaAlertCount(long adminId) {
        return jdbc.queryForObject("select count(*) from notifications where type = 'URGENT_SLA_BREACHED' and recipient_id = ?",
                Long.class, adminId);
    }

    @Test
    void settingsFlowsOnRealPostgres() throws Exception {
        long adminId = jdbc.queryForObject("select min(id) from users where role = 'ADMIN'", Long.class);
        var admin = as(adminId, Role.ADMIN);
        long customerId = user("Settings Customer", "CUSTOMER");
        long proId = user("Settings Pro", "PROFESSIONAL");

        // --- SLA sweep: alert once, mark the booking, never twice
        long first = overdueUrgentBooking(customerId);
        long before = slaAlertCount(adminId);
        assertThat(slaAlerts.alertOverdue(Instant.now())).isGreaterThanOrEqualTo(1);
        assertThat(slaAlertCount(adminId)).isGreaterThan(before);
        assertThat(jdbc.queryForObject("select sla_alert_sent_at is not null from bookings where id = ?", Boolean.class, first)).isTrue();
        assertThat(slaAlerts.alertOverdue(Instant.now())).isZero();

        // --- preferences: default on, mute SLA alerts, the sweep still marks the booking but stays silent
        JsonNode prefs = body(mvc.perform(get("/api/admin/settings/preferences").with(admin)));
        assertThat(prefs.get("criticalSlaAlerts").asBoolean()).isTrue();
        assertThat(prefs.get("newProfessionalOnboarding").asBoolean()).isTrue();
        prefs = body(mvc.perform(put("/api/admin/settings/preferences").with(admin).contentType("application/json")
                .content("{\"criticalSlaAlerts\":false}")));
        assertThat(prefs.get("criticalSlaAlerts").asBoolean()).isFalse();
        assertThat(prefs.get("newProfessionalOnboarding").asBoolean()).isTrue();
        long second = overdueUrgentBooking(customerId);
        long mutedBefore = slaAlertCount(adminId);
        assertThat(slaAlerts.alertOverdue(Instant.now())).isGreaterThanOrEqualTo(1);
        assertThat(slaAlertCount(adminId)).isEqualTo(mutedBefore);
        assertThat(jdbc.queryForObject("select sla_alert_sent_at is not null from bookings where id = ?", Boolean.class, second)).isTrue();

        // --- profile extras (display-only) on the admin's own profile
        body(mvc.perform(put("/api/users/profile").with(admin).contentType("application/json")
                .content("{\"adminTitle\":\"Operations Head\",\"location\":\"Bengaluru\"}")));
        JsonNode me = body(mvc.perform(get("/api/users/profile").with(admin)));
        assertThat(me.get("adminTitle").asText()).isEqualTo("Operations Head");
        assertThat(me.get("location").asText()).isEqualTo("Bengaluru");

        // --- audit log: an assign is recorded with the actor, filterable by action / actor / day
        mvc.perform(patch("/api/bookings/" + first + "/assign").with(admin).contentType("application/json")
                .content("{\"professionalId\":" + proId + "}")).andExpect(status().isOk());
        JsonNode log = body(mvc.perform(get("/api/admin/audit-log").param("action", "BOOKING_ASSIGNED")
                .param("actorId", String.valueOf(adminId)).with(admin)));
        assertThat(log.get("content").get(0).get("targetId").asLong()).isEqualTo(first);
        assertThat(log.get("content").get(0).get("summary").asText()).contains("GRV-" + first);
        assertThat(log.get("content").get(0).get("actionLabel").asText()).isNotBlank();
        JsonNode all = body(mvc.perform(get("/api/admin/audit-log").param("from", "2000-01-01").param("to", "2999-01-01").with(admin)));
        assertThat(all.get("content")).anySatisfy(n -> assertThat(n.get("action").asText()).isEqualTo("PREFERENCES_UPDATED"));
        assertThat(all.get("content")).anySatisfy(n -> assertThat(n.get("action").asText()).isEqualTo("PROFILE_UPDATED"));
        assertThat(body(mvc.perform(get("/api/admin/audit-log").param("from", "2000-01-01").param("to", "2000-01-02").with(admin)))
                .get("totalElements").asLong()).isZero();
        assertThat(body(mvc.perform(get("/api/admin/audit-log/actions").with(admin)))).isNotEmpty();

        // --- system status: real probes
        JsonNode status = body(mvc.perform(get("/api/admin/system/status").with(admin)));
        assertThat(status.get("components")).hasSize(4);
        JsonNode db = null;
        for (JsonNode c : status.get("components")) {
            if (c.get("key").asText().equals("database")) {
                db = c;
            }
        }
        assertThat(db.get("status").asText()).isEqualTo("UP");
        assertThat(db.get("latencyMs").asLong()).isGreaterThanOrEqualTo(0);

        // restore for re-runs
        mvc.perform(put("/api/admin/settings/preferences").with(admin).contentType("application/json")
                .content("{\"criticalSlaAlerts\":true}")).andExpect(status().isOk());
    }
}
