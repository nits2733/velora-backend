package com.velora.backend.staging;

import com.cloudinary.Cloudinary;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.velora.backend.entity.user.Role;
import com.velora.backend.exception.MediaUploadException;
import com.velora.backend.dto.media.MediaUploadResponse;
import com.velora.backend.service.media.CloudinaryCleanupService;
import com.velora.backend.service.media.MediaUploadService;
import com.velora.backend.service.upload.FileStorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static com.velora.backend.controller.common.WebLayerSupport.as;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Opt-in (VELORA_STAGING_PG_URL, localhost only): the whole stack - security, controllers, services, real
 * transactions, scheduler logic, caches - on a real PostgreSQL. Cloudinary is replaced by an in-memory fake that
 * records what exists and what was destroyed, so nothing here can touch a real Cloudinary account.
 */
@EnabledIfEnvironmentVariable(named = "VELORA_STAGING_PG_URL", matches = "jdbc:postgresql://(localhost|127\\.0\\.0\\.1)[:/].*")
@SpringBootTest(properties = {
        "spring.datasource.url=${VELORA_STAGING_PG_URL}",
        "spring.datasource.username=${VELORA_STAGING_PG_USER:postgres}",
        "spring.datasource.password=${VELORA_STAGING_PG_PASSWORD:staging}",
        "app.media-cleanup.enabled=false",                 // the test drives the sweeps itself
        "app.media-cleanup.initial-backoff=PT0S",
        "app.rate-limit.media-upload-capacity=1000"})
@AutoConfigureMockMvc
@ActiveProfiles("local")
class CatalogueEndToEndStagingTest {

    /** In-memory stand-in for Cloudinary. */
    static class FakeCloud implements MediaUploadService {
        final Set<String> live = Collections.synchronizedSet(new LinkedHashSet<>());
        final List<String> destroyed = Collections.synchronizedList(new ArrayList<>());
        final AtomicInteger failNextDestroys = new AtomicInteger();
        final String cloudName;

        FakeCloud(String cloudName) {
            this.cloudName = cloudName;
        }

        @Override public MediaUploadResponse uploadImage(MultipartFile file, String folder) {
            String id = "velora/" + folder + "/" + UUID.randomUUID().toString().substring(0, 8);
            live.add(id);
            return new MediaUploadResponse("https://res.cloudinary.com/" + cloudName + "/image/upload/v1/" + id + ".jpg",
                    id, "jpg", 10L, 1, 1);
        }
        @Override public void deleteImage(String publicId) {
            if (failNextDestroys.getAndUpdate(n -> Math.max(0, n - 1)) > 0) {
                throw new MediaUploadException("simulated Cloudinary outage");
            }
            live.remove(publicId);
            destroyed.add(publicId);
        }
        @Override public void validate(MultipartFile file) { }
        @Override public MediaUploadResponse uploadImageBytes(byte[] bytes, String contentType, String folder) {
            return uploadImage(null, folder);
        }
    }

    /** Legacy endpoint's storage: remembers the sub-folder it was asked to use. */
    static class FakeStorage implements FileStorageService {
        final List<String> subfolders = new ArrayList<>();
        final String cloudName;
        FakeStorage(String cloudName) { this.cloudName = cloudName; }
        @Override public String store(MultipartFile file, String subfolder) {
            subfolders.add(subfolder);
            return "https://res.cloudinary.com/" + cloudName + "/image/upload/v1/velora/" + subfolder + "/" + UUID.randomUUID().toString().substring(0, 8) + ".jpg";
        }
        @Override public boolean isRemote() { return true; }
    }

    @TestConfiguration
    static class Fakes {
        @Bean @Primary FakeCloud fakeCloud(Cloudinary cloudinary) { return new FakeCloud(cloudinary.config.cloudName); }
        @Bean @Primary FakeStorage fakeStorage(Cloudinary cloudinary) { return new FakeStorage(cloudinary.config.cloudName); }
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired MediaUploadService mediaUploadService;
    @Autowired FileStorageService fileStorageService;
    @Autowired CloudinaryCleanupService cleanup;

    FakeCloud cloud;
    final RequestPostProcessor admin = as(1L, Role.ADMIN);
    final RequestPostProcessor pro = as(2L, Role.PROFESSIONAL);
    final RequestPostProcessor customer = as(3L, Role.CUSTOMER);
    final String run = UUID.randomUUID().toString().substring(0, 6);
    static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0, 0, 0, 0, 0, 0, 0, 0, 0};

    @BeforeEach
    void guard() {
        assertThat(mediaUploadService).as("Cloudinary must be the in-memory fake").isInstanceOf(FakeCloud.class);
        assertThat(fileStorageService).isInstanceOf(FakeStorage.class);
        cloud = (FakeCloud) mediaUploadService;
        cloud.failNextDestroys.set(0);
    }

    // --- helpers ---------------------------------------------------------------------------------------

    JsonNode body(org.springframework.test.web.servlet.ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    JsonNode upload(String folder, RequestPostProcessor who) throws Exception {
        return body(mvc.perform(multipart("/api/media/upload").file(new MockMultipartFile("file", "a.jpg", "image/jpeg", JPEG))
                .param("folder", folder).with(who)).andExpect(status().isCreated()));
    }

    long newCategory(String name, String group) throws Exception {
        return body(mvc.perform(post("/api/categories").with(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"" + name + "-" + run + "\",\"serviceGroup\":\"" + group + "\"}"))
                .andExpect(status().isCreated())).get("id").asLong();
    }

    String itemJson(long categoryId, String title, String status, List<JsonNode> images) throws Exception {
        List<String> urls = images.stream().map(i -> "\"" + i.get("secureUrl").asText() + "\"").toList();
        List<String> ids = images.stream().map(i -> "\"" + i.get("publicId").asText() + "\"").toList();
        return "{\"title\":\"" + title + "\",\"categoryId\":" + categoryId + ",\"status\":\"" + status + "\",\"images\":" + urls
                + ",\"imagePublicIds\":" + ids + ",\"styleTags\":[\"Japandi\"]}";
    }

    long newItem(long categoryId, String title, String status, List<JsonNode> images) throws Exception {
        return body(mvc.perform(post("/api/portfolio").with(admin).contentType(MediaType.APPLICATION_JSON)
                .content(itemJson(categoryId, title, status, images))).andExpect(status().isCreated())).get("id").asLong();
    }

    void sweep() {
        cleanup.expireUnattachedUploads();
        cleanup.processDue();
    }

    int queued() {
        return jdbc.queryForObject("SELECT count(*) FROM cloudinary_cleanup_tasks", Integer.class);
    }

    // --- scenarios -------------------------------------------------------------------------------------

    @Test
    void categoryImageLifecycle() throws Exception {
        long cat = newCategory("CatImg", "HOME_PROJECT");
        JsonNode first = upload("categories", admin);
        assertThat(first.get("secure_url").asText()).isEqualTo(first.get("secureUrl").asText());
        assertThat(first.get("public_id").asText()).isEqualTo(first.get("publicId").asText());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM cloudinary_uploads WHERE public_id = ?", Integer.class,
                first.get("publicId").asText())).as("tracked until attached").isEqualTo(1);

        mvc.perform(patch("/api/categories/" + cat + "/image").with(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"imageUrl\":\"" + first.get("secureUrl").asText() + "\",\"publicId\":\"" + first.get("publicId").asText() + "\"}"))
                .andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT image_public_id FROM categories WHERE id = ?", String.class, cat))
                .isEqualTo(first.get("publicId").asText());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM cloudinary_uploads WHERE public_id = ?", Integer.class,
                first.get("publicId").asText())).as("attached: no longer tracked").isZero();

        JsonNode second = upload("categories", admin);
        mvc.perform(patch("/api/categories/" + cat + "/image").with(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"imageUrl\":\"" + second.get("secureUrl").asText() + "\"}")).andExpect(status().isOk());   // id derived from URL
        assertThat(jdbc.queryForObject("SELECT image_public_id FROM categories WHERE id = ?", String.class, cat))
                .isEqualTo(second.get("publicId").asText());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM cloudinary_cleanup_tasks WHERE public_id = ?", Integer.class,
                first.get("publicId").asText())).as("old image queued").isEqualTo(1);
        assertThat(cloud.live).as("nothing destroyed before the sweep").contains(first.get("publicId").asText());

        sweep();

        assertThat(cloud.live).doesNotContain(first.get("publicId").asText()).contains(second.get("publicId").asText());
        assertThat(cloud.destroyed).contains(first.get("publicId").asText()).doesNotContain(second.get("publicId").asText());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM cloudinary_cleanup_tasks WHERE public_id = ?", Integer.class,
                first.get("publicId").asText())).isZero();
    }

    @Test
    void portfolioGalleryLifecycleOrderingAndPublishing() throws Exception {
        long cat = newCategory("Gallery", "HOME_PROJECT");
        List<JsonNode> imgs = new ArrayList<>();
        for (int i = 0; i < 4; i++) imgs.add(upload("portfolio", admin));
        JsonNode a = imgs.get(0), b = imgs.get(1), c = imgs.get(2), d = imgs.get(3);

        long item = newItem(cat, "Gallery " + run, "ACTIVE", List.of(a, b, c));
        assertThat(jdbc.queryForList("SELECT image_public_id FROM portfolio_item_images WHERE portfolio_item_id = ? ORDER BY sort_order",
                String.class, item)).containsExactly(a.get("publicId").asText(), b.get("publicId").asText(), c.get("publicId").asText());
        assertThat(jdbc.queryForObject("SELECT cover_image_public_id FROM portfolio_items WHERE id = ?", String.class, item))
                .isEqualTo(a.get("publicId").asText());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM cloudinary_uploads WHERE public_id IN (?,?,?)", Integer.class,
                a.get("publicId").asText(), b.get("publicId").asText(), c.get("publicId").asText())).isZero();

        // customer sees it, with the complete ordered gallery and the dashboard's own URLs
        JsonNode detail = body(mvc.perform(get("/api/explore/designs/" + item)).andExpect(status().isOk()));
        assertThat(detail.get("images")).extracting(JsonNode::asText)
                .containsExactly(a.get("secureUrl").asText(), b.get("secureUrl").asText(), c.get("secureUrl").asText());
        assertThat(detail.get("coverImageUrl").asText()).isEqualTo(a.get("secureUrl").asText());

        // replace the cover, drop b, reorder: d, c  -> a and b are released, c and d stay
        mvc.perform(put("/api/portfolio/" + item).with(admin).contentType(MediaType.APPLICATION_JSON)
                .content(itemJson(cat, "Gallery " + run, "ACTIVE", List.of(d, c)))).andExpect(status().isOk());
        assertThat(jdbc.queryForList("SELECT image_public_id FROM portfolio_item_images WHERE portfolio_item_id = ? ORDER BY sort_order",
                String.class, item)).containsExactly(d.get("publicId").asText(), c.get("publicId").asText());
        assertThat(jdbc.queryForList("SELECT public_id FROM cloudinary_cleanup_tasks WHERE public_id IN (?,?,?,?)", String.class,
                a.get("publicId").asText(), b.get("publicId").asText(), c.get("publicId").asText(), d.get("publicId").asText()))
                .containsExactlyInAnyOrder(a.get("publicId").asText(), b.get("publicId").asText());
        sweep();
        assertThat(cloud.destroyed).contains(a.get("publicId").asText(), b.get("publicId").asText())
                .doesNotContain(c.get("publicId").asText(), d.get("publicId").asText());
        assertThat(cloud.live).contains(c.get("publicId").asText(), d.get("publicId").asText());

        // unpublish -> gone from the customer API immediately (cache evicted after commit); publish -> back
        mvc.perform(get("/api/explore/designs?search=Gallery " + run)).andExpect(status().isOk());   // warm the cache
        mvc.perform(patch("/api/portfolio/" + item + "/status").with(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"DRAFT\"}")).andExpect(status().isOk());
        mvc.perform(get("/api/explore/designs/" + item)).andExpect(status().isNotFound());
        assertThat(body(mvc.perform(get("/api/explore/designs?search=Gallery " + run))).get("totalElements").asInt()).isZero();
        mvc.perform(patch("/api/portfolio/" + item + "/status").with(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"ACTIVE\"}")).andExpect(status().isOk());
        assertThat(body(mvc.perform(get("/api/explore/designs?search=Gallery " + run))).get("totalElements").asInt()).isEqualTo(1);

        // delete -> remaining assets queued and destroyed
        mvc.perform(delete("/api/portfolio/" + item).with(admin)).andExpect(status().isNoContent());
        sweep();
        assertThat(cloud.live).doesNotContain(c.get("publicId").asText(), d.get("publicId").asText());
    }

    @Test
    void categoryHidingReassignmentAndDeletion() throws Exception {
        long src = newCategory("Src", "HOME_PROJECT");
        long dst = newCategory("Dst", "HOME_PROJECT");
        long other = newCategory("OtherGroup", "INDIVIDUAL_SERVICE");
        JsonNode catImg = upload("categories", admin);
        mvc.perform(patch("/api/categories/" + src + "/image").with(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"imageUrl\":\"" + catImg.get("secureUrl").asText() + "\"}")).andExpect(status().isOk());
        long item = newItem(src, "Reassign " + run, "ACTIVE", List.of(upload("portfolio", admin)));

        // cannot delete while it has designs; wrong target group / same target rejected
        mvc.perform(delete("/api/categories/" + src).with(admin)).andExpect(status().isConflict());
        mvc.perform(post("/api/categories/" + src + "/reassign").with(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"targetCategoryId\":" + other + "}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/categories/" + src + "/reassign").with(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"targetCategoryId\":" + src + "}")).andExpect(status().isBadRequest());

        // hiding the category hides its designs from customers, and the category from the public list
        mvc.perform(patch("/api/categories/" + dst).with(admin).contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/categories/" + src + "/reassign").with(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"targetCategoryId\":" + dst + "}")).andExpect(status().isConflict());     // hidden target refused
        mvc.perform(patch("/api/categories/" + dst).with(admin).contentType(MediaType.APPLICATION_JSON).content("{\"active\":true}"))
                .andExpect(status().isOk());

        JsonNode moved = body(mvc.perform(post("/api/categories/" + src + "/reassign").with(admin)
                .contentType(MediaType.APPLICATION_JSON).content("{\"targetCategoryId\":" + dst + ",\"deleteSource\":true}"))
                .andExpect(status().isOk()));
        assertThat(moved.get("movedPortfolioItems").asInt()).isEqualTo(1);
        assertThat(moved.get("sourceDeleted").asBoolean()).isTrue();
        assertThat(jdbc.queryForObject("SELECT category_id FROM portfolio_items WHERE id = ?", Long.class, item)).isEqualTo(dst);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM categories WHERE id = ?", Integer.class, src)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM cloudinary_cleanup_tasks WHERE public_id = ?", Integer.class,
                catImg.get("publicId").asText())).isEqualTo(1);
        sweep();
        assertThat(cloud.destroyed).contains(catImg.get("publicId").asText());

        // customers: the moved design is under the target category
        JsonNode detail = body(mvc.perform(get("/api/explore/designs/" + item)).andExpect(status().isOk()));
        assertThat(detail.get("categoryId").asLong()).isEqualTo(dst);
        // hide target: design disappears for customers, category disappears from the public list but not the admin one
        mvc.perform(patch("/api/categories/" + dst).with(admin).contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/explore/designs/" + item)).andExpect(status().isNotFound());
        assertThat(body(mvc.perform(get("/api/categories"))).findValuesAsText("id")).doesNotContain(String.valueOf(dst));
        assertThat(body(mvc.perform(get("/api/categories?includeInactive=true").with(admin))).findValuesAsText("id")).contains(String.valueOf(dst));
        assertThat(body(mvc.perform(get("/api/categories?includeInactive=true").with(customer))).findValuesAsText("id"))
                .as("includeInactive ignored for non-admins").doesNotContain(String.valueOf(dst));
        // booking-referenced / non-empty categories keep their protections
        mvc.perform(delete("/api/categories/" + dst).with(admin)).andExpect(status().isConflict());   // still has the design
    }

    @Test
    void sharedAssetIsNotDestroyedWhileAnotherRecordUsesIt() throws Exception {
        long cat = newCategory("Shared", "HOME_PROJECT");
        JsonNode shared = upload("portfolio", admin);
        long item = newItem(cat, "Shared " + run, "ACTIVE", List.of(shared));
        mvc.perform(patch("/api/categories/" + cat + "/image").with(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"imageUrl\":\"" + shared.get("secureUrl").asText() + "\"}")).andExpect(status().isOk());

        mvc.perform(delete("/api/portfolio/" + item).with(admin)).andExpect(status().isNoContent());
        sweep();

        assertThat(cloud.live).as("the category still uses it").contains(shared.get("publicId").asText());
        assertThat(cloud.destroyed).doesNotContain(shared.get("publicId").asText());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM cloudinary_cleanup_tasks WHERE public_id = ?", Integer.class,
                shared.get("publicId").asText())).as("task dropped, not retried forever").isZero();
    }

    @Test
    void cloudinaryOutageNeverAffectsDataAndIsRetried() throws Exception {
        long cat = newCategory("Outage", "HOME_PROJECT");
        JsonNode old = upload("portfolio", admin), fresh = upload("portfolio", admin);
        long item = newItem(cat, "Outage " + run, "ACTIVE", List.of(old));
        cloud.failNextDestroys.set(1);

        mvc.perform(put("/api/portfolio/" + item).with(admin).contentType(MediaType.APPLICATION_JSON)
                .content(itemJson(cat, "Outage " + run, "ACTIVE", List.of(fresh)))).andExpect(status().isOk());
        sweep();

        assertThat(jdbc.queryForObject("SELECT cover_image_public_id FROM portfolio_items WHERE id = ?", String.class, item))
                .as("DB change stands").isEqualTo(fresh.get("publicId").asText());
        assertThat(jdbc.queryForMap("SELECT attempts, status, last_error FROM cloudinary_cleanup_tasks WHERE public_id = ?",
                old.get("publicId").asText())).containsEntry("attempts", 1).containsEntry("status", "PENDING")
                .containsEntry("last_error", "simulated Cloudinary outage");
        assertThat(cloud.live).contains(old.get("publicId").asText());

        jdbc.update("UPDATE cloudinary_cleanup_tasks SET next_attempt_at = now() WHERE public_id = ?", old.get("publicId").asText());
        sweep();
        assertThat(cloud.live).doesNotContain(old.get("publicId").asText()).contains(fresh.get("publicId").asText());
    }

    @Test
    void abandonedUploadsExpireOnlyWhenUnreferenced() throws Exception {
        JsonNode abandoned = upload("portfolio", admin);
        JsonNode attached = upload("categories", admin);
        long cat = newCategory("Attach", "HOME_PROJECT");
        // attach one WITHOUT going through the normal path to prove the sweep re-checks references
        jdbc.update("UPDATE categories SET image_url = ?, image_public_id = ? WHERE id = ?", attached.get("secureUrl").asText(),
                attached.get("publicId").asText(), cat);
        JsonNode avatar = upload("avatars", pro);     // other workflows are never tracked
        assertThat(jdbc.queryForObject("SELECT count(*) FROM cloudinary_uploads WHERE public_id = ?", Integer.class,
                avatar.get("publicId").asText())).isZero();

        jdbc.update("UPDATE cloudinary_uploads SET uploaded_at = now() - interval '2 days' WHERE public_id IN (?,?)",
                abandoned.get("publicId").asText(), attached.get("publicId").asText());
        sweep();

        assertThat(cloud.destroyed).contains(abandoned.get("publicId").asText())
                .doesNotContain(attached.get("publicId").asText(), avatar.get("publicId").asText());
        assertThat(cloud.live).contains(attached.get("publicId").asText(), avatar.get("publicId").asText());
        JsonNode st = body(mvc.perform(get("/api/media/cleanup/status").with(admin)).andExpect(status().isOk()));
        assertThat(st.has("unattachedUploads") && st.has("pendingCleanupTasks") && st.has("failedCleanupTasks")).isTrue();
        mvc.perform(get("/api/media/cleanup/status").with(pro)).andExpect(status().isForbidden());
    }

    @Test
    void designPinsAndMaterialInspectorRoundTripAndFollowTheCover() throws Exception {
        long cat = newCategory("Pins", "HOME_PROJECT");
        JsonNode cover = upload("portfolio", admin), newCover = upload("portfolio", admin);
        String base = itemJson(cat, "Pins " + run, "ACTIVE", List.of(cover));
        String withDetail = base.substring(0, base.length() - 1)
                + ",\"hotspots\":[{\"x\":0.62,\"y\":0.31,\"title\":\"Planter Grid\",\"body\":\"Modular pockets\"},{\"x\":0.1,\"y\":0.9,\"title\":\"Drip Tray\"}]"
                + ",\"materialDetails\":[{\"name\":\"Wall-Mounted Planters\",\"finish\":\"Powder-Coated\",\"alternative\":\"Terracotta\"}]}";
        long item = body(mvc.perform(post("/api/portfolio").with(admin).contentType(MediaType.APPLICATION_JSON).content(withDetail))
                .andExpect(status().isCreated())).get("id").asLong();

        JsonNode detail = body(mvc.perform(get("/api/explore/designs/" + item)).andExpect(status().isOk()));
        assertThat(detail.get("hotspots")).hasSize(2);
        assertThat(detail.get("hotspots").get(0).get("title").asText()).isEqualTo("Planter Grid");
        assertThat(detail.get("hotspots").get(0).get("x").decimalValue()).isEqualByComparingTo("0.62");
        assertThat(detail.get("hotspots").get(1).has("body")).isFalse();
        assertThat(detail.get("materialDetails").get(0).get("name").asText()).isEqualTo("Wall-Mounted Planters");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM portfolio_item_hotspots WHERE portfolio_item_id = ?", Integer.class, item)).isEqualTo(2);

        // omitted fields on PUT keep both blocks (cover unchanged)
        mvc.perform(put("/api/portfolio/" + item).with(admin).contentType(MediaType.APPLICATION_JSON).content(base)).andExpect(status().isOk());
        assertThat(body(mvc.perform(get("/api/explore/designs/" + item))).get("hotspots")).hasSize(2);

        // replacing the cover without re-sending pins drops them (they would sit on another photo); materials stay
        mvc.perform(put("/api/portfolio/" + item).with(admin).contentType(MediaType.APPLICATION_JSON)
                .content(itemJson(cat, "Pins " + run, "ACTIVE", List.of(newCover)))).andExpect(status().isOk());
        JsonNode after = body(mvc.perform(get("/api/explore/designs/" + item)));
        assertThat(after.has("hotspots")).isFalse();
        assertThat(after.get("materialDetails")).hasSize(1);

        // an empty list clears; deleting the item cascades the rows
        mvc.perform(put("/api/portfolio/" + item).with(admin).contentType(MediaType.APPLICATION_JSON)
                .content(itemJson(cat, "Pins " + run, "ACTIVE", List.of(newCover)).replaceFirst("}$", ",\"materialDetails\":[]}"))).andExpect(status().isOk());
        assertThat(body(mvc.perform(get("/api/explore/designs/" + item))).has("materialDetails")).isFalse();
        mvc.perform(delete("/api/portfolio/" + item).with(admin)).andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM portfolio_item_hotspots WHERE portfolio_item_id = ?", Integer.class, item)).isZero();
    }

    @Test
    void uploadAuthorizationMatrix() throws Exception {

        MockMultipartFile f = new MockMultipartFile("file", "a.jpg", "image/jpeg", JPEG);
        // /api/media/upload: [folder, role, expected status]
        Object[][] media = {
                {"portfolio", admin, 201}, {"categories", admin, 201}, {"pro-portfolio", admin, 201},
                {"portfolio", pro, 403}, {"categories", pro, 403}, {"Portfolio/x", pro, 403}, {"category", pro, 403},
                {"portfolio", customer, 403}, {"categories", customer, 403},
                {"pro-portfolio", pro, 201}, {"pro-portfolio/covers", pro, 201}, {"pro-portfolio", customer, 403},
                {"avatars", pro, 201}, {"inspiration", customer, 201}, {"avatars", admin, 201},
                {"../x", admin, 400},
        };
        for (Object[] row : media) {
            mvc.perform(multipart("/api/media/upload").file(f).param("folder", (String) row[0]).with((RequestPostProcessor) row[1]))
                    .andExpect(status().is((Integer) row[2]));
        }
        mvc.perform(multipart("/api/media/upload").file(f).param("folder", "portfolio")).andExpect(status().isUnauthorized());

        // legacy /api/uploads: professionals can never write into the admin namespaces
        FakeStorage storage = (FakeStorage) fileStorageService;
        storage.subfolders.clear();
        String[] purposes = {"PORTFOLIO_COVER", "PORTFOLIO_IMAGE"};
        for (String p : purposes) {
            mvc.perform(multipart("/api/uploads").file(f).param("purpose", p).with(admin)).andExpect(status().isCreated());
            mvc.perform(multipart("/api/uploads").file(f).param("purpose", p).with(pro)).andExpect(status().isCreated());
            mvc.perform(multipart("/api/uploads").file(f).param("purpose", p).with(customer)).andExpect(status().isForbidden());
        }
        assertThat(storage.subfolders).containsExactly("portfolio-covers", "pro-portfolio/covers", "portfolio-gallery", "pro-portfolio/gallery");
        mvc.perform(multipart("/api/uploads").file(f).param("purpose", "AVATAR").with(customer)).andExpect(status().isCreated());
        mvc.perform(multipart("/api/uploads").file(f).param("purpose", "BOOKING_INSPIRATION").with(customer)).andExpect(status().isCreated());
    }
}
