package com.velora.backend.staging;

import com.velora.backend.entity.portfolio.PortfolioItem;
import com.velora.backend.entity.portfolio.PortfolioItemStyleTag;
import com.velora.backend.entity.portfolio.PortfolioStatus;
import com.velora.backend.repository.portfolio.PortfolioItemRepository;
import com.velora.backend.repository.portfolio.PortfolioStyleStats;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Opt-in: runs only when {@code VELORA_STAGING_PG_URL} points at a DISPOSABLE local PostgreSQL (jdbc:postgresql://localhost|127.0.0.1...,
 * user/password from VELORA_STAGING_PG_USER / VELORA_STAGING_PG_PASSWORD). Applies Flyway up to V35, seeds legacy data,
 * applies V36+ and then checks the result, validates the JPA mapping against the real schema (ddl-auto=validate) and
 * compares the Criteria style aggregation with the previous in-memory implementation.
 */
@EnabledIfEnvironmentVariable(named = "VELORA_STAGING_PG_URL", matches = "jdbc:postgresql://(localhost|127\\.0\\.0\\.1)[:/].*")
@DataJpaTest(properties = {
        "spring.datasource.url=${VELORA_STAGING_PG_URL}",
        "spring.datasource.username=${VELORA_STAGING_PG_USER:postgres}",
        "spring.datasource.password=${VELORA_STAGING_PG_PASSWORD:staging}",
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=validate"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(com.velora.backend.config.JpaAuditingConfig.class)
class PostgresMigrationAndStylesVerificationTest {

    private static final String URL = System.getenv("VELORA_STAGING_PG_URL");
    private static final String USER = System.getenv().getOrDefault("VELORA_STAGING_PG_USER", "postgres");
    private static final String PASSWORD = System.getenv().getOrDefault("VELORA_STAGING_PG_PASSWORD", "staging");

    private static final String CLD = "https://res.cloudinary.com/democloud/image/upload/";

    @BeforeAll
    static void migrate() throws Exception {
        if (URL == null) {
            return;
        }
        try (Connection c = DriverManager.getConnection(URL, USER, PASSWORD); Statement s = c.createStatement()) {
            s.execute("DROP SCHEMA public CASCADE; CREATE SCHEMA public;");
        }
        Flyway.configure().dataSource(URL, USER, PASSWORD).locations("classpath:db/migration").target("35").load().migrate();
        try (Connection c = DriverManager.getConnection(URL, USER, PASSWORD); Statement s = c.createStatement()) {
            s.execute(SEED);
        }
        Flyway.configure().dataSource(URL, USER, PASSWORD).locations("classpath:db/migration").load().migrate();
    }

    // Legacy data as it exists before V36: every kind of URL the backfill must (not) convert.
    private static final String SEED = """
        INSERT INTO categories (id, name, service_group, image_url) VALUES
          (9001, 'C managed',     'HOME_PROJECT', '%1$sv1712345/velora/categories/kitchen_ab12.jpg'),
          (9002, 'C no version',  'HOME_PROJECT', '%1$svelora/categories/bath.png'),
          (9003, 'C external',    'HOME_PROJECT', 'https://images.unsplash.com/photo-1.jpg'),
          (9004, 'C local files', 'HOME_PROJECT', 'http://localhost:8080/files/portfolio-covers/a.jpg'),
          (9005, 'C avatar ns',   'HOME_PROJECT', '%1$sv1/velora/avatars/someone.jpg'),
          (9006, 'C transformed', 'HOME_PROJECT', '%1$sw_300,c_fill/v1/velora/categories/t.jpg'),
          (9007, 'C null image',  'HOME_PROJECT', NULL),
          (9008, 'C hidden',      'HOME_PROJECT', NULL);
        UPDATE categories SET active = FALSE WHERE id = 9008;
        INSERT INTO categories (id, name, service_group, parent_id) VALUES (9009, 'C child of hidden', 'HOME_PROJECT', 9008);
        INSERT INTO users (id, email, password_hash, full_name, role, auth_provider)
          SELECT 9100, 'staging-pro@example.test', 'x', 'Staging Pro', 'PROFESSIONAL', 'LOCAL'
          WHERE NOT EXISTS (SELECT 1 FROM users WHERE id = 9100);
        INSERT INTO portfolio_items (id, title, category_id, professional_id, cover_image_url, status) VALUES
          (9201, 'P managed',  9001, 9100, '%1$sv1/velora/portfolio/cover1.jpg', 'ACTIVE'),
          (9202, 'P external', 9001, 9100, 'https://images.unsplash.com/photo-2.jpg', 'ACTIVE'),
          (9203, 'P draft',    9001, 9100, '%1$sv1/velora/portfolio/draft.jpg', 'DRAFT'),
          (9204, 'P hidden',   9008, 9100, NULL, 'ACTIVE'),
          (9205, 'P childhid', 9009, 9100, NULL, 'ACTIVE'),
          (9206, 'P child ok', 9002, 9100, NULL, 'ACTIVE');
        INSERT INTO portfolio_item_images (portfolio_item_id, image_url, sort_order) VALUES
          (9201, '%1$sv1/velora/portfolio/cover1.jpg', 0),
          (9201, '%1$sv1/velora/portfolio/gal2.webp', 1),
          (9201, 'https://images.unsplash.com/photo-3.jpg', 2),
          (9202, 'https://images.unsplash.com/photo-2.jpg', 0),
          (9203, '%1$sv1/velora/portfolio/draft.jpg', 0);
        INSERT INTO portfolio_item_style_tags (portfolio_item_id, tag, sort_order) VALUES
          (9201, 'Japandi', 0), (9201, 'Warm Minimal', 1),
          (9202, 'japandi', 0),
          (9203, 'Draft Only', 0),
          (9204, 'Hidden Only', 0),
          (9205, 'Hidden Child Only', 0),
          (9206, 'JAPANDI', 0), (9206, 'Industrial', 1);
        """.formatted(CLD);

    @Autowired private JdbcTemplate jdbc;
    @Autowired private PortfolioItemRepository portfolioItemRepository;

    private String one(String sql) {
        return jdbc.queryForObject(sql, String.class);
    }

    @Test
    void migrationsAppliedAndSchemaObjectsExist() {
        assertThat(jdbc.queryForObject("SELECT max(version::int) FROM flyway_schema_history WHERE success", Integer.class))
                .isGreaterThanOrEqualTo(37);
        assertThat(jdbc.queryForList("SELECT column_name FROM information_schema.columns WHERE table_name IN "
                + "('categories','portfolio_items','portfolio_item_images') AND column_name LIKE '%public_id'", String.class))
                .containsExactlyInAnyOrder("image_public_id", "cover_image_public_id", "image_public_id");
        assertThat(jdbc.queryForList("SELECT indexname FROM pg_indexes WHERE tablename IN ('categories','portfolio_items',"
                + "'portfolio_item_images','cloudinary_cleanup_tasks','cloudinary_uploads')", String.class))
                .contains("idx_categories_image_public_id", "idx_portfolio_items_cover_public_id",
                        "idx_portfolio_item_images_public_id", "idx_cloudinary_cleanup_due", "uq_cloudinary_cleanup_public_id",
                        "idx_cloudinary_uploads_uploaded_at", "uq_cloudinary_uploads_public_id");
    }

    @Test
    void existingRecordsAreIntact() {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM categories WHERE id BETWEEN 9001 AND 9009", Integer.class)).isEqualTo(9);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM portfolio_items WHERE id BETWEEN 9201 AND 9206", Integer.class)).isEqualTo(6);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM portfolio_item_images WHERE portfolio_item_id BETWEEN 9201 AND 9206", Integer.class)).isEqualTo(5);
        // URLs untouched
        assertThat(one("SELECT image_url FROM categories WHERE id = 9001")).isEqualTo(CLD + "v1712345/velora/categories/kitchen_ab12.jpg");
        assertThat(one("SELECT cover_image_url FROM portfolio_items WHERE id = 9202")).isEqualTo("https://images.unsplash.com/photo-2.jpg");
        assertThat(jdbc.queryForList("SELECT image_url FROM portfolio_item_images WHERE portfolio_item_id = 9201 ORDER BY sort_order", String.class))
                .hasSize(3).element(2).isEqualTo("https://images.unsplash.com/photo-3.jpg");
    }

    @Test
    void publicIdsAreBackfilledOnlyWhenSafelyIdentifiable() {
        assertThat(one("SELECT image_public_id FROM categories WHERE id = 9001")).isEqualTo("velora/categories/kitchen_ab12");
        assertThat(one("SELECT image_public_id FROM categories WHERE id = 9002")).isEqualTo("velora/categories/bath");
        for (int id : new int[] {9003, 9004, 9005, 9006, 9007}) {   // external, local, avatars namespace, transformed, null
            assertThat(one("SELECT image_public_id FROM categories WHERE id = " + id)).as("category " + id).isNull();
        }
        assertThat(one("SELECT cover_image_public_id FROM portfolio_items WHERE id = 9201")).isEqualTo("velora/portfolio/cover1");
        assertThat(one("SELECT cover_image_public_id FROM portfolio_items WHERE id = 9202")).isNull();
        assertThat(jdbc.queryForList("SELECT image_public_id FROM portfolio_item_images WHERE portfolio_item_id = 9201 ORDER BY sort_order", String.class))
                .containsExactly("velora/portfolio/cover1", "velora/portfolio/gal2", null);
    }

    @Test
    void cleanupAndUploadTablesAcceptRowsAndEnforceUniqueness() {
        jdbc.update("INSERT INTO cloudinary_cleanup_tasks (public_id) VALUES ('velora/portfolio/x')");
        assertThat(one("SELECT status FROM cloudinary_cleanup_tasks WHERE public_id = 'velora/portfolio/x'")).isEqualTo("PENDING");
        org.junit.jupiter.api.Assertions.assertThrows(org.springframework.dao.DuplicateKeyException.class,
                () -> jdbc.update("INSERT INTO cloudinary_cleanup_tasks (public_id) VALUES ('velora/portfolio/x')"));
    }

    @Test
    void criteriaStylesMatchThePreviousInMemoryImplementation() {
        List<PortfolioStyleStats.StyleTagCount> sql = portfolioItemRepository.countVisibleStyleTags();

        // The implementation this replaced, verbatim in behaviour.
        Map<String, long[]> counts = new HashMap<>();
        Map<String, String> spelling = new HashMap<>();
        for (PortfolioItem item : portfolioItemRepository.findAllByOrderByIdDesc()) {
            boolean visible = item.getCategory().isActive()
                    && (item.getCategory().getParent() == null || item.getCategory().getParent().isActive());
            if (item.getStatus() != PortfolioStatus.ACTIVE || !visible) {
                continue;
            }
            for (PortfolioItemStyleTag tag : item.getStyleTags()) {
                String key = tag.getTag().toLowerCase(Locale.ROOT);
                counts.computeIfAbsent(key, k -> new long[1])[0]++;
                spelling.putIfAbsent(key, tag.getTag());
            }
        }
        List<PortfolioStyleStats.StyleTagCount> old = counts.entrySet().stream()
                .map(e -> new PortfolioStyleStats.StyleTagCount(spelling.get(e.getKey()), e.getValue()[0]))
                .sorted(Comparator.comparingLong(PortfolioStyleStats.StyleTagCount::count).reversed()
                        .thenComparing(s -> s.tag().toLowerCase(Locale.ROOT)))
                .toList();

        System.out.println("STYLES old=" + old + " new=" + sql);
        assertThat(sql).extracting(r -> r.tag().toLowerCase(Locale.ROOT)).containsExactlyElementsOf(
                old.stream().map(r -> r.tag().toLowerCase(Locale.ROOT)).toList());          // same set and order
        assertThat(sql).extracting(PortfolioStyleStats.StyleTagCount::count).containsExactlyElementsOf(
                old.stream().map(PortfolioStyleStats.StyleTagCount::count).toList());       // same counts
        assertThat(sql).isEqualTo(old);                                                     // identical: tags, spelling, counts, order
        assertThat(sql.stream().filter(r -> r.tag().equalsIgnoreCase("japandi")).findFirst().orElseThrow().count()).isEqualTo(3);

    }
}
