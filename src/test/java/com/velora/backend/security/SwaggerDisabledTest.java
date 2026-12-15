package com.velora.backend.security;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Without SWAGGER_ENABLED the API map is not served (the local profile turns it on; here it is forced off). */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:swaggeroff;DB_CLOSE_DELAY=-1",
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "springdoc.api-docs.enabled=false",
        "springdoc.swagger-ui.enabled=false",
        "app.media-cleanup.enabled=false",
        "app.notifications.sla-alerts-enabled=false"})
@AutoConfigureMockMvc
@ActiveProfiles("local")
class SwaggerDisabledTest {

    @Autowired MockMvc mvc;

    @Test
    void openApiDocsAreNotServed() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isNotFound());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isNotFound());
    }
}
