package com.velora.backend.controller.portfolio;

import com.velora.backend.controller.common.WebLayerTest;
import com.velora.backend.dto.portfolio.DesignHotspot;
import com.velora.backend.dto.portfolio.ExploreDesignDetailResponse;
import com.velora.backend.dto.portfolio.MaterialDetail;
import com.velora.backend.entity.user.Role;
import com.velora.backend.service.portfolio.ExploreService;
import com.velora.backend.service.portfolio.PortfolioItemService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static com.velora.backend.controller.common.WebLayerSupport.as;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({PortfolioItemController.class, ExploreController.class})
@WebLayerTest
class DesignDetailWebTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private PortfolioItemService portfolioItemService;
    @MockBean private ExploreService exploreService;

    private String body(String hotspots, String materials) {
        return "{\"title\":\"T\",\"categoryId\":8" + (hotspots == null ? "" : ",\"hotspots\":" + hotspots)
                + (materials == null ? "" : ",\"materialDetails\":" + materials) + "}";
    }

    private void rejects(String json) throws Exception {
        mockMvc.perform(post("/api/portfolio").with(as(1L, Role.ADMIN)).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(portfolioItemService);
    }

    @Test
    void pinPositionsMustBeFractionsOfTheCover() throws Exception {
        rejects(body("[{\"x\":1.2,\"y\":0.5,\"title\":\"a\"}]", null));
        rejects(body("[{\"x\":0.5,\"y\":-0.1,\"title\":\"a\"}]", null));
        rejects(body("[{\"y\":0.5,\"title\":\"a\"}]", null));
    }

    @Test
    void pinTextRulesAndCountAreEnforced() throws Exception {
        rejects(body("[{\"x\":0.5,\"y\":0.5}]", null));                                            // title required
        rejects(body("[{\"x\":0.5,\"y\":0.5,\"title\":\"" + "a".repeat(61) + "\"}]", null));
        rejects(body("[{\"x\":0.5,\"y\":0.5,\"title\":\"a\",\"body\":\"" + "b".repeat(241) + "\"}]", null));
        String nine = IntStream.range(0, 9).mapToObj(i -> "{\"x\":0.5,\"y\":0.5,\"title\":\"p" + i + "\"}")
                .collect(Collectors.joining(",", "[", "]"));
        rejects(body(nine, null));                                                                  // max 8
    }

    @Test
    void materialDetailNameIsRequiredAndTextIsBounded() throws Exception {
        rejects(body(null, "[{\"finish\":\"Matte\"}]"));
        rejects(body(null, "[{\"name\":\"Oak\",\"description\":\"" + "d".repeat(301) + "\"}]"));
    }

    @Test
    void exploreDetailCarriesTheNewFieldsAndOmitsThemWhenEmpty() throws Exception {
        when(exploreService.get(7L)).thenReturn(new ExploreDesignDetailResponse(7L, "T", null, 8L, "Balcony",
                "https://img/c.jpg", null, null, null, List.of("https://img/c.jpg"), null, null, null, null, null, null,
                null, Instant.parse("2026-12-01T00:00:00Z"),
                List.of(new DesignHotspot(new BigDecimal("0.62"), new BigDecimal("0.31"), "Planter Grid", "Modular pockets")),
                List.of(new MaterialDetail("Wall-Mounted Planters", "Powder-Coated", "Steel troughs", null, "Terracotta"))));
        when(exploreService.get(8L)).thenReturn(new ExploreDesignDetailResponse(8L, "Plain", null, 8L, "Balcony",
                null, null, null, null, List.of(), null, null, null, null, null, null, null, Instant.now()));

        mockMvc.perform(get("/api/explore/designs/7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hotspots[0].x").value(0.62))
                .andExpect(jsonPath("$.hotspots[0].title").value("Planter Grid"))
                .andExpect(jsonPath("$.hotspots[0].body").value("Modular pockets"))
                .andExpect(jsonPath("$.materialDetails[0].name").value("Wall-Mounted Planters"))
                .andExpect(jsonPath("$.materialDetails[0].alternative").value("Terracotta"))
                .andExpect(jsonPath("$.materialDetails[0].suitability").doesNotExist());
        mockMvc.perform(get("/api/explore/designs/8"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hotspots").doesNotExist())
                .andExpect(jsonPath("$.materialDetails").doesNotExist());
    }
}
