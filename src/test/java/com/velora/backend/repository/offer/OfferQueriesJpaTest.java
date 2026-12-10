package com.velora.backend.repository.offer;

import com.velora.backend.entity.offer.Offer;
import com.velora.backend.entity.offer.OfferTargetType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.Sort;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The "live" rule against a real (H2) schema: switch, start, end, and ordering. */
@DataJpaTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop"})
@org.springframework.context.annotation.Import(com.velora.backend.config.JpaAuditingConfig.class)
class OfferQueriesJpaTest {

    private static final Instant NOW = Instant.parse("2026-12-10T12:00:00Z");
    private static final Sort ORDER = Sort.by("sortOrder").ascending().and(Sort.by("id").ascending());

    @Autowired private OfferRepository offers;

    private Offer offer(String title, boolean active, Instant start, Instant end, int order) {
        return offers.save(Offer.builder().title(title).targetType(OfferTargetType.NONE).active(active)
                .startsAt(start).endsAt(end).sortOrder(order).build());
    }

    private List<String> live() {
        return offers.findAll(OfferSpecifications.liveAt(NOW), ORDER).stream().map(Offer::getTitle).toList();
    }

    @Test
    void emptyWhenThereAreNoOffers() {
        assertThat(live()).isEmpty();
    }

    @Test
    void anOpenEndedActiveOfferIsLive() {
        offer("always", true, null, null, 0);
        assertThat(live()).containsExactly("always");
    }

    @Test
    void hiddenWhenSwitchedOffNotYetStartedOrAlreadyEnded() {
        offer("off", false, null, null, 0);
        offer("future", true, NOW.plusSeconds(1), null, 0);
        offer("past", true, null, NOW.minusSeconds(1), 0);
        offer("ends-exactly-now", true, null, NOW, 0);
        offer("window", true, NOW.minusSeconds(60), NOW.plusSeconds(60), 0);
        offer("starts-exactly-now", true, NOW, null, 0);

        assertThat(live()).containsExactlyInAnyOrder("window", "starts-exactly-now");
    }

    @Test
    void orderedBySortOrderThenId() {
        offer("c", true, null, null, 5);
        offer("a", true, null, null, 1);
        offer("b1", true, null, null, 3);
        offer("b2", true, null, null, 3);

        assertThat(live()).containsExactly("a", "b1", "b2", "c");
    }
}
