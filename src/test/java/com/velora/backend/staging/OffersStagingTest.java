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

import static com.velora.backend.controller.common.WebLayerSupport.as;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Opt-in (localhost Postgres only): V42 against the entity (ddl validate) and the whole offers flow over HTTP. */
@EnabledIfEnvironmentVariable(named = "VELORA_STAGING_PG_URL", matches = "jdbc:postgresql://(localhost|127\\.0\\.0\\.1)[:/].*")
@SpringBootTest(properties = {
        "spring.datasource.url=${VELORA_STAGING_PG_URL}",
        "spring.datasource.username=${VELORA_STAGING_PG_USER:postgres}",
        "spring.datasource.password=${VELORA_STAGING_PG_PASSWORD:staging}",
        "app.media-cleanup.enabled=false",
        "app.notifications.sla-alerts-enabled=false"})
@AutoConfigureMockMvc
@ActiveProfiles("local")
class OffersStagingTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;

    private JsonNode body(ResultActions r, int expected) throws Exception {
        String text = r.andExpect(status().is(expected)).andReturn().getResponse().getContentAsString();
        return text.isBlank() ? null : json.readTree(text);
    }

    @Test
    void offersFlowOnRealPostgres() throws Exception {
        jdbc.update("delete from offers");
        var admin = as(1L, Role.ADMIN);
        long category = jdbc.queryForObject("select id from categories where parent_id is null and active limit 1", Long.class);

        // empty is [] and public
        JsonNode none = body(mvc.perform(get("/api/offers/active")), 200);
        assertThat(none.isArray()).isTrue();
        assertThat(none).isEmpty();

        // validation
        body(mvc.perform(post("/api/admin/offers").with(admin).contentType("application/json")
                .content("{\"targetType\":\"NONE\"}")), 400);
        body(mvc.perform(post("/api/admin/offers").with(admin).contentType("application/json")
                .content("{\"title\":\"x\",\"targetType\":\"SERVICE\"}")), 400);
        body(mvc.perform(post("/api/admin/offers").with(admin).contentType("application/json")
                .content("{\"title\":\"x\",\"targetType\":\"SERVICE\",\"targetValue\":\"99999999\"}")), 400);
        body(mvc.perform(post("/api/admin/offers").with(admin).contentType("application/json")
                .content("{\"title\":\"x\",\"targetType\":\"NONE\",\"startsAt\":\"2026-12-02T00:00:00Z\",\"endsAt\":\"2026-12-01T00:00:00Z\"}")), 400);

        // two live offers, ordered by sortOrder; one scheduled, one expired, one off
        long second = body(mvc.perform(post("/api/admin/offers").with(admin).contentType("application/json")
                .content("{\"title\":\"Second\",\"targetType\":\"SERVICE\",\"targetValue\":\"" + category + "\",\"sortOrder\":2}")), 201).get("id").asLong();
        long first = body(mvc.perform(post("/api/admin/offers").with(admin).contentType("application/json")
                .content("{\"eyebrow\":\"LIMITED OFFER\",\"title\":\"First\",\"ctaLabel\":\"Claim offer\",\"targetType\":\"EXPLORE\",\"sortOrder\":1,\"endsAt\":\"2999-12-31T18:29:59Z\"}")), 201).get("id").asLong();
        body(mvc.perform(post("/api/admin/offers").with(admin).contentType("application/json")
                .content("{\"title\":\"Future\",\"targetType\":\"NONE\",\"startsAt\":\"2999-01-01T00:00:00Z\"}")), 201);
        body(mvc.perform(post("/api/admin/offers").with(admin).contentType("application/json")
                .content("{\"title\":\"Past\",\"targetType\":\"NONE\",\"endsAt\":\"2000-01-01T00:00:00Z\"}")), 201);
        long off = body(mvc.perform(post("/api/admin/offers").with(admin).contentType("application/json")
                .content("{\"title\":\"Off\",\"targetType\":\"NONE\",\"active\":false}")), 201).get("id").asLong();

        JsonNode live = body(mvc.perform(get("/api/offers/active")), 200);
        assertThat(live).hasSize(2);
        assertThat(live.get(0).get("title").asText()).isEqualTo("First");
        assertThat(live.get(0).get("targetType").asText()).isEqualTo("EXPLORE");
        assertThat(live.get(0).has("subtitle")).isTrue();                    // null is sent, not omitted
        assertThat(live.get(0).get("subtitle").isNull()).isTrue();
        assertThat(live.get(0).get("endsAt").asText()).isEqualTo("2999-12-31T18:29:59Z");
        assertThat(live.get(1).get("targetValue").asText()).isEqualTo(String.valueOf(category));

        // admin list: everything, with computed statuses
        JsonNode all = body(mvc.perform(get("/api/admin/offers").with(admin)), 200);
        assertThat(all).hasSize(5);
        assertThat(all.findValuesAsText("status")).containsExactlyInAnyOrder("LIVE", "LIVE", "SCHEDULED", "EXPIRED", "OFF");

        // price block round-trips as numbers and is validated
        body(mvc.perform(post("/api/admin/offers").with(admin).contentType("application/json")
                .content("{\"title\":\"bad\",\"targetType\":\"NONE\",\"originalPrice\":100,\"price\":200}")), 400);
        JsonNode priced = body(mvc.perform(put("/api/admin/offers/" + first).with(admin).contentType("application/json")
                .content("{\"originalPrice\":1499,\"price\":499,\"priceLabel\":\"Inspection fee\",\"footnote\":\"100% waived once you approve the quote\"}")), 200);
        assertThat(priced.get("originalPrice").decimalValue()).isEqualByComparingTo("1499");
        assertThat(priced.get("price").decimalValue()).isEqualByComparingTo("499");
        JsonNode pub = body(mvc.perform(get("/api/offers/active")), 200).get(0);
        assertThat(pub.get("price").decimalValue()).isEqualByComparingTo("499");
        assertThat(pub.get("priceLabel").asText()).isEqualTo("Inspection fee");
        assertThat(pub.get("footnote").asText()).startsWith("100% waived");

        // toggle + partial update (omitted keeps, null clears)

        body(mvc.perform(patch("/api/admin/offers/" + second + "/active").with(admin).contentType("application/json")
                .content("{\"active\":false}")), 200);
        assertThat(body(mvc.perform(get("/api/offers/active")), 200)).hasSize(1);
        JsonNode updated = body(mvc.perform(put("/api/admin/offers/" + first).with(admin).contentType("application/json")
                .content("{\"title\":\"First v2\",\"eyebrow\":null}")), 200);
        assertThat(updated.get("title").asText()).isEqualTo("First v2");
        assertThat(updated.get("eyebrow").isNull()).isTrue();
        assertThat(updated.get("ctaLabel").asText()).isEqualTo("Claim offer");

        // auth
        mvc.perform(get("/api/admin/offers")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/offers").with(as(2L, Role.CUSTOMER))).andExpect(status().isForbidden());

        // delete
        mvc.perform(delete("/api/admin/offers/" + off).with(admin)).andExpect(status().isNoContent());
        mvc.perform(delete("/api/admin/offers/" + off).with(admin)).andExpect(status().isNotFound());

        // the routes are in the OpenAPI document
        String docs = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(docs).contains("\"/api/offers/active\"", "\"/api/admin/offers\"", "\"/api/admin/offers/{id}\"",
                "\"/api/admin/offers/{id}/active\"");

        jdbc.update("delete from offers");
    }
}
