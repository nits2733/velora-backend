package com.velora.backend.repository.portfolio;

import com.velora.backend.config.JpaAuditingConfig;
import com.velora.backend.entity.media.CleanupStatus;
import com.velora.backend.entity.media.CloudinaryCleanupTask;
import com.velora.backend.entity.portfolio.Category;
import com.velora.backend.entity.portfolio.PortfolioItem;
import com.velora.backend.entity.portfolio.PortfolioItemImage;
import com.velora.backend.entity.portfolio.PortfolioItemStyleTag;
import com.velora.backend.entity.portfolio.PortfolioStatus;
import com.velora.backend.entity.portfolio.ServiceGroup;
import com.velora.backend.repository.media.CloudinaryCleanupTaskRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The queries behind the asset lifecycle and the style aggregation, against a real (H2) schema. */
@DataJpaTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop"})
@Import(JpaAuditingConfig.class)
class AssetAndStyleQueriesJpaTest {

    @Autowired private TestEntityManager em;
    @Autowired private PortfolioItemRepository portfolioItemRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private CloudinaryCleanupTaskRepository taskRepository;

    private Category category(String name, boolean active, Category parent) {
        return em.persist(Category.builder().name(name).serviceGroup(ServiceGroup.HOME_PROJECT)
                .active(active).parent(parent).build());
    }

    private PortfolioItem item(Category category, PortfolioStatus status, String coverId, String... tags) {
        PortfolioItem item = PortfolioItem.builder().title("t").category(category).status(status)
                .coverImagePublicId(coverId).build();
        for (int i = 0; i < tags.length; i++) {
            item.getStyleTags().add(PortfolioItemStyleTag.builder().portfolioItem(item).tag(tags[i]).sortOrder(i).build());
        }
        return em.persist(item);
    }

    // --- shared-asset checks -----------------------------------------------------------------------

    @Test
    void referenceChecksSeeCategoryCoverAndGalleryUse() {
        Category c = em.persist(Category.builder().name("K").serviceGroup(ServiceGroup.HOME_PROJECT)
                .imagePublicId("velora/categories/k").build());
        PortfolioItem p = item(c, PortfolioStatus.ACTIVE, "velora/portfolio/cover");
        p.getImages().add(PortfolioItemImage.builder().portfolioItem(p).imageUrl("u").imagePublicId("velora/portfolio/g")
                .sortOrder(0).build());
        em.flush();
        em.clear();

        assertThat(categoryRepository.existsByImagePublicId("velora/categories/k")).isTrue();
        assertThat(categoryRepository.existsByImagePublicId("velora/categories/none")).isFalse();
        assertThat(portfolioItemRepository.existsByCoverImagePublicId("velora/portfolio/cover")).isTrue();
        assertThat(portfolioItemRepository.existsByImagesImagePublicId("velora/portfolio/g")).isTrue();
        assertThat(portfolioItemRepository.existsByImagesImagePublicId("velora/portfolio/cover")).isFalse();
        assertThat(portfolioItemRepository.findByCategoryId(c.getId())).hasSize(1);
    }

    // --- cleanup queue -----------------------------------------------------------------------------

    @Test
    void anAssetCanBeQueuedOnlyOnce() {
        taskRepository.saveAndFlush(CloudinaryCleanupTask.builder().publicId("velora/a").nextAttemptAt(Instant.now()).build());

        assertThatThrownBy(() -> taskRepository.saveAndFlush(
                CloudinaryCleanupTask.builder().publicId("velora/a").nextAttemptAt(Instant.now()).build()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void onlyPendingTasksThatAreDueAreFetched() {
        Instant now = Instant.now();
        taskRepository.save(CloudinaryCleanupTask.builder().publicId("velora/due").nextAttemptAt(now.minusSeconds(5)).build());
        taskRepository.save(CloudinaryCleanupTask.builder().publicId("velora/later").nextAttemptAt(now.plusSeconds(600)).build());
        taskRepository.save(CloudinaryCleanupTask.builder().publicId("velora/failed").status(CleanupStatus.FAILED)
                .nextAttemptAt(now.minusSeconds(5)).build());
        taskRepository.flush();

        assertThat(taskRepository.findByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAsc(
                CleanupStatus.PENDING, now, PageRequest.of(0, 10)))
                .extracting(CloudinaryCleanupTask::getPublicId).containsExactly("velora/due");
        assertThat(taskRepository.findByPublicIdIn(List.of("velora/later", "velora/zzz"))).hasSize(1);
    }

    // --- style aggregation --------------------------------------------------------------------------

    @Test
    void styleCountsMergeCaseCountOnlyVisibleDesignsAndSortMostUsedFirst() {
        Category visible = category("Kitchen", true, null);
        Category hidden = category("Hidden", false, null);
        Category childOfHidden = category("Child", true, hidden);
        Category childOfVisible = category("Pantry", true, visible);

        item(visible, PortfolioStatus.ACTIVE, null, "Japandi", "Warm Minimal");
        item(childOfVisible, PortfolioStatus.ACTIVE, null, "japandi");
        item(visible, PortfolioStatus.DRAFT, null, "Draft Only");
        item(hidden, PortfolioStatus.ACTIVE, null, "Hidden Only");
        item(childOfHidden, PortfolioStatus.ACTIVE, null, "Hidden Child Only");
        em.flush();
        em.clear();

        List<PortfolioStyleStats.StyleTagCount> counts = portfolioItemRepository.countVisibleStyleTags();

        assertThat(counts).hasSize(2);
        assertThat(counts.get(0).count()).isEqualTo(2);
        assertThat(counts.get(0).tag()).isEqualToIgnoringCase("japandi");
        assertThat(counts.get(1)).isEqualTo(new PortfolioStyleStats.StyleTagCount("Warm Minimal", 1));
    }

    @Test
    void styleCountIsEmptyWithoutVisibleDesigns() {
        assertThat(portfolioItemRepository.countVisibleStyleTags()).isEmpty();
    }
}
