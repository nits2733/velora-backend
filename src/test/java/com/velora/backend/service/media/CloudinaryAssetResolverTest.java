package com.velora.backend.service.media;

import org.junit.jupiter.api.Test;

import java.util.List;


import static com.velora.backend.service.media.MediaTestSupport.url;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CloudinaryAssetResolverTest {

    private final CloudinaryAssetResolver resolver = MediaTestSupport.resolver();

    @Test
    void derivesPublicIdFromOwnDeliveryUrl() {
        assertThat(resolver.publicIdFromUrl(url("velora/portfolio/living-room_ab12")))
                .isEqualTo("velora/portfolio/living-room_ab12");
        assertThat(resolver.publicIdFromUrl("https://res.cloudinary.com/demo/image/upload/velora/categories/x.png"))
                .isEqualTo("velora/categories/x");
    }

    @Test
    void yieldsNothingForUrlsThatCannotBeIdentifiedSafely() {
        assertThat(resolver.publicIdFromUrl(null)).isNull();
        assertThat(resolver.publicIdFromUrl("http://localhost:8080/files/portfolio-covers/a.jpg")).isNull();
        assertThat(resolver.publicIdFromUrl("https://images.unsplash.com/photo-1.jpg")).isNull();
        // another Cloudinary account
        assertThat(resolver.publicIdFromUrl("https://res.cloudinary.com/someone-else/image/upload/v1/velora/a/b.jpg")).isNull();
        // outside the app's folder
        assertThat(resolver.publicIdFromUrl("https://res.cloudinary.com/demo/image/upload/v1/samples/cat.jpg")).isNull();
        // transformed delivery URL
        assertThat(resolver.publicIdFromUrl("https://res.cloudinary.com/demo/image/upload/w_300,c_fill/v1/velora/a/b.jpg")).isNull();
    }

    @Test
    void suppliedPublicIdMustMatchTheUrl() {
        assertThat(resolver.resolve(url("velora/portfolio/a"), "velora/portfolio/a")).isEqualTo("velora/portfolio/a");
        assertThatThrownBy(() -> resolver.resolve(url("velora/portfolio/a"), "velora/portfolio/other"))
                .isInstanceOf(IllegalArgumentException.class);
        // an id outside the app folder can never be injected, even if the URL "contains" it
        assertThatThrownBy(() -> resolver.resolve("https://x/samples/cat.jpg", "samples/cat"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void onlyCatalogueNamespacesAreEverResolvedOrDestroyable() {
        for (String ns : List.of("portfolio", "categories", "portfolio-covers", "portfolio-gallery", "pro-portfolio/covers")) {
            assertThat(CloudinaryAssetResolver.isManaged("velora/" + ns + "/x1")).as(ns).isTrue();
        }
        for (String other : List.of("velora/avatars/a", "velora/inspiration/a", "velora/vision/results/a", "velora/uploads/a",
                "samples/cat", "velora/portfolio", "velora/portfolioX/a")) {
            assertThat(CloudinaryAssetResolver.isManaged(other)).as(other).isFalse();
        }
        assertThat(resolver.publicIdFromUrl(url("velora/avatars/a"))).isNull();
        assertThatThrownBy(() -> resolver.resolve(url("velora/avatars/a"), "velora/avatars/a"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void blankUrlHasNoPublicId() {
        assertThat(resolver.resolve(null, "velora/a")).isNull();
        assertThat(resolver.resolve(" ", null)).isNull();
    }
}
