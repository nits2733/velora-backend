package com.velora.backend.security;

import com.velora.backend.controller.common.WebLayerSupport;
import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.booking.RequestType;
import com.velora.backend.entity.portfolio.Category;
import com.velora.backend.entity.portfolio.ServiceGroup;
import com.velora.backend.entity.quotation.Quotation;
import com.velora.backend.entity.quotation.QuotationStatus;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.repository.booking.BookingRepository;
import com.velora.backend.repository.portfolio.CategoryRepository;
import com.velora.backend.repository.quotation.QuotationRepository;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.service.auth.EmailService;
import com.velora.backend.service.quotation.QuotationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Security remediation checks that need the real stack (validation, services, JPA, row locks) on H2.
 * The same flows should also be exercised on PostgreSQL where row-lock behaviour matters
 * ({@code com.velora.backend.staging.ConcurrencyStagingTest}).
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:remediation;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=20000",
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.media-cleanup.enabled=false", "app.cloudinary.url=", "app.cloudinary.cloud-name=velora-dev",
        "app.notifications.sla-alerts-enabled=false"})
@AutoConfigureMockMvc
@ActiveProfiles("local")
class SecurityRemediationIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired CategoryRepository categories;
    @Autowired BookingRepository bookings;
    @Autowired QuotationRepository quotations;
    @Autowired QuotationService quotationService;
    @MockBean EmailService emailService;

    private User user(Role role) {
        return users.save(User.builder().email(UUID.randomUUID() + "@velora.test").passwordHash("x")
                .fullName("T").role(role).emailVerified(true).build());
    }

    // ---- stored image URLs ---------------------------------------------------------------------------

    @Test
    void aCustomerCannotStoreAnExternalOrScriptImageUrlAsTheirAvatar() throws Exception {
        User customer = user(Role.CUSTOMER);
        for (String bad : new String[]{"javascript:alert(1)", "https://attacker.example/p.gif", "data:text/html;base64,AAAA"}) {
            mvc.perform(put("/api/users/profile").with(WebLayerSupport.as(customer.getId(), Role.CUSTOMER))
                            .contentType("application/json").content("{\"avatarUrl\":\"" + bad + "\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("avatarUrl must be an image uploaded through the app"));
        }
        mvc.perform(put("/api/users/profile").with(WebLayerSupport.as(customer.getId(), Role.CUSTOMER))
                        .contentType("application/json")
                        .content("{\"avatarUrl\":\"https://res.cloudinary.com/velora-dev/image/upload/v1/avatars/me.jpg\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void bookingInspirationUrlsMustBeAppImagesAndAtMostTen() throws Exception {
        User customer = user(Role.CUSTOMER);
        Category category = categories.save(Category.builder().name("Painting").serviceGroup(ServiceGroup.INDIVIDUAL_SERVICE).active(true).build());
        String when = Instant.now().plus(3, ChronoUnit.DAYS).toString();
        String base = "{\"requestType\":\"INDIVIDUAL_SERVICE\",\"categoryId\":" + category.getId()
                + ",\"scheduledAt\":\"" + when + "\",\"inspirationImageUrls\":";

        mvc.perform(post("/api/bookings").with(WebLayerSupport.as(customer.getId(), Role.CUSTOMER))
                        .contentType("application/json").content(base + "[\"javascript:alert(1)\"]}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/bookings").with(WebLayerSupport.as(customer.getId(), Role.CUSTOMER))
                        .contentType("application/json")
                        .content(base + "[" + "\"https://res.cloudinary.com/velora-dev/image/upload/v1/inspiration/a.jpg\",".repeat(10)
                                + "\"https://res.cloudinary.com/velora-dev/image/upload/v1/inspiration/b.jpg\"]}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/bookings").with(WebLayerSupport.as(customer.getId(), Role.CUSTOMER))
                        .contentType("application/json")
                        .content(base + "[\"https://res.cloudinary.com/velora-dev/image/upload/v1/inspiration/a.jpg\"]}"))
                .andExpect(status().isCreated());
    }

    // ---- quotation numbers ---------------------------------------------------------------------------

    @Test
    void aQuotationWithAHostileExponentOrMismatchedLineIsRefusedQuickly() throws Exception {
        User customer = user(Role.CUSTOMER);
        User pro = user(Role.PROFESSIONAL);
        Booking booking = bookings.save(Booking.builder().customer(customer).professional(pro)
                .requestType(RequestType.INDIVIDUAL_SERVICE).status(BookingStatus.CONFIRMED)
                .scheduledAt(Instant.now().plus(1, ChronoUnit.DAYS)).build());

        // The professional authoring endpoint is retired: a professional can no longer write a quotation.
        mvc.perform(put("/api/bookings/" + booking.getId() + "/quotation").with(WebLayerSupport.as(pro.getId(), Role.PROFESSIONAL))
                        .contentType("application/json")
                        .content("{\"lineItems\":[{\"description\":\"x\",\"amount\":1}]}"))
                .andExpect(status().is4xxClientError());

        String path = "/api/commercial/bookings/" + booking.getId() + "/quotation";
        long start = System.nanoTime();
        mvc.perform(put(path).with(WebLayerSupport.as(1L, Role.ADMIN))
                        .contentType("application/json")
                        .content("{\"costLines\":[],\"lineItems\":[{\"description\":\"x\",\"amount\":1e50000000}]}"))
                .andExpect(status().isBadRequest());
        assertThat((System.nanoTime() - start) / 1_000_000).as("ms").isLessThan(3000);

        mvc.perform(put(path).with(WebLayerSupport.as(1L, Role.ADMIN))
                        .contentType("application/json")
                        .content("{\"costLines\":[],\"lineItems\":[{\"description\":\"x\",\"quantity\":100,\"unitPrice\":500.00,\"amount\":1.00}]}"))
                .andExpect(status().isBadRequest());
    }

    // ---- professional-authored catalogue items --------------------------------------------------------

    @Test
    void aProfessionalCannotPublishAnItemToTheCatalogue() throws Exception {
        User pro = user(Role.PROFESSIONAL);
        Category category = categories.save(Category.builder().name("Design").serviceGroup(ServiceGroup.HOME_PROJECT).active(true).build());

        mvc.perform(post("/api/portfolio").with(WebLayerSupport.as(pro.getId(), Role.PROFESSIONAL))
                        .contentType("application/json")
                        .content("{\"title\":\"Mine\",\"categoryId\":" + category.getId() + ",\"status\":\"ACTIVE\",\"badge\":\"Velora Verified\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"));

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/explore/designs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.title=='Mine')]").isEmpty());
    }

    // ---- concurrent state changes ---------------------------------------------------------------------

    @Test
    void acceptAndRejectRacingOnOneQuotationHaveExactlyOneWinner() throws Exception {
        User customer = user(Role.CUSTOMER);
        User pro = user(Role.PROFESSIONAL);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < 25; round++) {
                Booking booking = bookings.save(Booking.builder().customer(customer).professional(pro)
                        .requestType(RequestType.INDIVIDUAL_SERVICE).status(BookingStatus.CONFIRMED)
                        .scheduledAt(Instant.now().plus(1, ChronoUnit.DAYS)).build());
                quotations.save(Quotation.builder().booking(booking).status(QuotationStatus.SENT)
                        .totalAmount(BigDecimal.TEN).build());
                long bookingId = booking.getId();

                CountDownLatch go = new CountDownLatch(1);
                Callable<Boolean> accept = () -> attempt(go, () -> quotationService.accept(customer.getId(), bookingId));
                Callable<Boolean> reject = () -> attempt(go, () -> quotationService.reject(customer.getId(), bookingId, "no"));
                Future<Boolean> a = pool.submit(accept);
                Future<Boolean> r = pool.submit(reject);
                go.countDown();

                assertThat(java.util.List.of(a.get(), r.get()))
                        .as("round " + round + ": exactly one of accept/reject may succeed")
                        .containsExactlyInAnyOrder(true, false);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    private static boolean attempt(CountDownLatch go, Runnable action) throws InterruptedException {
        go.await();
        try {
            action.run();
            return true;
        } catch (InvalidStateTransitionException expected) {
            return false;
        }
    }
}
