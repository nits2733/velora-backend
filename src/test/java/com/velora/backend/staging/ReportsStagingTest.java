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
import org.springframework.test.web.servlet.ResultActions;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import static com.velora.backend.controller.common.WebLayerSupport.as;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Opt-in (localhost Postgres only): every report endpoint, end to end, on real PostgreSQL. Seeds a small, known
 * month in 2025 (so it cannot mix with other tests' data) with JDBC and checks the numbers the API returns.
 */
@EnabledIfEnvironmentVariable(named = "VELORA_STAGING_PG_URL", matches = "jdbc:postgresql://(localhost|127\\.0\\.0\\.1)[:/].*")
@SpringBootTest(properties = {
        "spring.datasource.url=${VELORA_STAGING_PG_URL}",
        "spring.datasource.username=${VELORA_STAGING_PG_USER:postgres}",
        "spring.datasource.password=${VELORA_STAGING_PG_PASSWORD:staging}",
        "app.media-cleanup.enabled=false"})
@AutoConfigureMockMvc
@ActiveProfiles("local")
class ReportsStagingTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;

    private static Timestamp ts(String instant) {
        return Timestamp.from(Instant.parse(instant));
    }

    private long user(String name, String role) {
        return jdbc.queryForObject("insert into users (email, password_hash, full_name, role) values (?, 'x', ?, ?) returning id",
                Long.class, UUID.randomUUID() + "@t.com", name, role);
    }

    private long category(String name, Long parent) {
        return jdbc.queryForObject("insert into categories (name, service_group, parent_id) values (?, 'INDIVIDUAL_SERVICE', ?) returning id",
                Long.class, name, parent);
    }

    private long booking(long customer, Long pro, Long category, String type, String city, boolean urgent, String status,
                         String createdAt, String reasonCode, String cancelledBy) {
        return jdbc.queryForObject("""
                insert into bookings (customer_id, professional_id, category_id, request_type, scheduled_at, status, urgent, city,
                                      cancellation_reason_code, cancelled_by, created_at, updated_at)
                values (?, ?, ?, ?, now() + interval '1 day', ?, ?, ?, ?, ?, ?, ?) returning id""", Long.class,
                customer, pro, category, type, status, urgent, city, reasonCode, cancelledBy, ts(createdAt), ts(createdAt));
    }

    private void event(long booking, String type, String toStatus, String at) {
        jdbc.update("insert into booking_timeline_events (booking_id, event_type, to_status, note, created_at) values (?, ?, ?, 'n', ?)",
                booking, type, toStatus, ts(at));
    }

    private JsonNode body(ResultActions r) throws Exception {
        return json.readTree(r.andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    @Test
    void everyReportOnRealPostgres() throws Exception {
        // re-runnable: clear what an earlier run seeded (this test only ever runs against a throwaway localhost database)
        jdbc.update("delete from quotations where booking_id in (select id from bookings where created_at >= '2025-01-01' and created_at < '2025-04-01')");
        jdbc.update("delete from bookings where created_at >= '2025-01-01' and created_at < '2025-04-01'");

        jdbc.update("delete from categories where name like 'Rpt %' and parent_id is not null");
        jdbc.update("delete from categories where name like 'Rpt %'");
        long adminId = jdbc.queryForObject("select min(id) from users where role = 'ADMIN'", Long.class);

        var admin = as(adminId, Role.ADMIN);
        long c1 = user("Repeat Customer", "CUSTOMER");
        long c2 = user("New Customer", "CUSTOMER");
        long pro = user("Report Pro", "PROFESSIONAL");
        jdbc.update("insert into professional_profiles (user_id, specialization, city) values (?, 'Painting', 'Pune')", pro);
        long top = category("Rpt Painting", null);
        long child = category("Rpt Wall painting", top);

        booking(c1, null, null, "INDIVIDUAL_SERVICE", "Pune", false, "COMPLETED", "2025-01-10T10:00:00Z", null, null);   // makes c1 a repeat customer
        long b1 = booking(c1, pro, child, "INDIVIDUAL_SERVICE", "Pune", true, "COMPLETED", "2025-03-05T10:00:00Z", null, null);
        long b2 = booking(c2, pro, top, "INDIVIDUAL_SERVICE", "Pune", false, "CANCELLED", "2025-03-06T10:00:00Z", "PRICE_MISMATCH", "CUSTOMER");
        booking(c1, null, null, "FULL_HOME_PROJECT", null, false, "PENDING_ASSIGNMENT", "2025-03-07T10:00:00Z", null, null);

        event(b1, "ASSIGNED", "PENDING", "2025-03-05T10:10:00Z");
        event(b1, "ASSIGNED", "PENDING", "2025-03-05T12:00:00Z");              // reassignment: must not reset time-to-assign
        event(b1, "STATUS_CHANGED", "CONFIRMED", "2025-03-05T13:00:00Z");
        event(b1, "COMPLETED", "COMPLETED", "2025-03-09T10:00:00Z");
        event(b2, "ASSIGNED", "PENDING", "2025-03-06T10:40:00Z");
        event(b2, "CANCELLED", "CANCELLED", "2025-03-08T10:00:00Z");
        event(b1, "QUOTATION_SENT", "PENDING", "2025-03-05T11:00:00Z");
        event(b1, "QUOTATION_ACCEPTED", "PENDING", "2025-03-05T15:00:00Z");
        jdbc.update("insert into quotations (booking_id, status, total_amount, viewed_at, created_at, updated_at) values (?, 'ACCEPTED', 12000, ?, ?, ?)",
                b1, ts("2025-03-05T11:30:00Z"), ts("2025-03-05T10:50:00Z"), ts("2025-03-05T15:00:00Z"));

        String from = "2025-03-01";
        String to = "2025-03-31";

        JsonNode overview = body(mvc.perform(get("/api/admin/reports/overview").param("from", from).param("to", to).with(admin)));
        assertThat(overview.at("/funnel/submitted").asLong()).isEqualTo(3);
        assertThat(overview.at("/funnel/assigned").asLong()).isEqualTo(2);
        assertThat(overview.at("/funnel/confirmed").asLong()).isEqualTo(1);
        assertThat(overview.at("/funnel/completed").asLong()).isEqualTo(1);
        assertThat(overview.at("/kpis/medianTimeToAssignMinutes/value").asDouble()).isEqualTo(25.0);     // 10 and 40 minutes
        assertThat(overview.at("/kpis/medianTimeToAssignMinutes/sampleSize").asLong()).isEqualTo(2);
        assertThat(overview.at("/kpis/customerRepeatRate/value").asDouble()).isEqualTo(50.0);           // c1 booked before, c2 did not
        assertThat(overview.at("/kpis/quotationAcceptanceRate/value").asDouble()).isEqualTo(100.0);
        assertThat(overview.at("/kpis/avgQuotationValue/value").asDouble()).isEqualTo(12000.0);
        assertThat(overview.at("/kpis/avgQuotationValue/previous").isNull()).isTrue();                    // nothing in the previous month
        assertThat(overview.at("/kpis/avgQuotationValue/change").isMissingNode()).isTrue();
        assertThat(overview.at("/timeToAssign/buckets/0/count").asLong()).isEqualTo(1);                  // 10 min → < 15
        assertThat(overview.at("/timeToAssign/buckets/2/count").asLong()).isEqualTo(1);                  // 40 min → 30–60
        assertThat(overview.at("/previousFrom").asText()).isEqualTo("2025-01-29");

        JsonNode breakdowns = body(mvc.perform(get("/api/admin/reports/breakdowns").param("from", from).param("to", to).with(admin)));
        assertThat(breakdowns.get("total").asLong()).isEqualTo(3);
        assertThat(breakdowns.at("/byCategory/0/name").asText()).isEqualTo("Rpt Painting");             // child rolled up into its parent
        assertThat(breakdowns.at("/byCategory/0/count").asLong()).isEqualTo(2);
        assertThat(breakdowns.at("/byCategory/1/name").asText()).isEqualTo("Uncategorised");
        assertThat(breakdowns.at("/byCity/0/city").asText()).isEqualTo("Pune");
        assertThat(breakdowns.at("/byCity/1/city").asText()).isEqualTo("Unknown");
        assertThat(breakdowns.at("/byType/INDIVIDUAL_SERVICE/count").asLong()).isEqualTo(2);
        assertThat(breakdowns.at("/cancellations/total").asLong()).isEqualTo(1);
        assertThat(breakdowns.at("/cancellations/byReason/0/code").asText()).isEqualTo("PRICE_MISMATCH");
        assertThat(breakdowns.at("/cancellations/byCancelledBy/CUSTOMER").asLong()).isEqualTo(1);

        JsonNode filtered = body(mvc.perform(get("/api/admin/reports/overview").param("from", from).param("to", to)
                .param("categoryId", String.valueOf(top)).param("city", "pune").param("requestType", "INDIVIDUAL_SERVICE").with(admin)));
        assertThat(filtered.at("/funnel/submitted").asLong()).isEqualTo(2);                               // the parent includes the child
        assertThat(body(mvc.perform(get("/api/admin/reports/overview").param("from", from).param("to", to)
                .param("city", "Unknown").with(admin))).at("/funnel/submitted").asLong()).isEqualTo(1);

        JsonNode pros = body(mvc.perform(get("/api/admin/reports/professionals").param("from", from).param("to", to).with(admin)));
        JsonNode row = null;
        for (JsonNode r : pros.get("content")) {
            if (r.get("professionalId").asLong() == pro) {
                row = r;
            }
        }
        assertThat(row).isNotNull();
        assertThat(row.get("jobsCompleted").asLong()).isEqualTo(1);
        assertThat(row.get("jobsAssigned").asLong()).isEqualTo(2);
        assertThat(row.get("completionRate").asDouble()).isEqualTo(50.0);
        assertThat(row.get("primaryCategory").asText()).isEqualTo("Rpt Painting");
        assertThat(pros.get("totalActiveProfessionals").asLong()).isGreaterThanOrEqualTo(1);

        JsonNode trend = body(mvc.perform(get("/api/admin/reports/trend").param("from", from).param("to", to).with(admin)));
        assertThat(trend.get("granularity").asText()).isEqualTo("DAY");
        assertThat(trend.get("points")).hasSize(31);
        long created = 0;
        double quoted = 0;
        for (JsonNode p : trend.get("points")) {
            created += p.get("created").asLong();
            quoted += p.get("quotedValue").asDouble();
        }
        assertThat(created).isEqualTo(3);
        assertThat(quoted).isEqualTo(12000.0);

        assertThat(body(mvc.perform(get("/api/admin/reports/demand-heatmap").param("from", from).param("to", to).with(admin)))
                .get("total").asLong()).isEqualTo(3);

        JsonNode qf = body(mvc.perform(get("/api/admin/reports/quotation-funnel").param("from", from).param("to", to).with(admin)));
        assertThat(qf.get("sent").asLong()).isEqualTo(1);
        assertThat(qf.get("viewed").asLong()).isEqualTo(1);
        assertThat(qf.get("accepted").asLong()).isEqualTo(1);
        assertThat(qf.get("medianHoursToDecision").asDouble()).isEqualTo(4.0);

        JsonNode urgent = body(mvc.perform(get("/api/admin/reports/urgent").param("from", from).param("to", to).with(admin)));
        assertThat(urgent.get("urgentCount").asLong()).isEqualTo(1);
        assertThat(urgent.at("/urgent/medianTimeToAssignMinutes").asDouble()).isEqualTo(10.0);
        assertThat(urgent.at("/normal/medianTimeToAssignMinutes").asDouble()).isEqualTo(40.0);

        mvc.perform(get("/api/admin/reports/overview").param("from", "2024-01-01").param("to", "2026-01-01").with(admin))
                .andExpect(status().isBadRequest());                                                      // over 366 days
    }
}
