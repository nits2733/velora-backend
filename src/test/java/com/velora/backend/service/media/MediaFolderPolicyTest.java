package com.velora.backend.service.media;

import com.velora.backend.entity.user.Role;
import com.velora.backend.exception.UnauthorizedActionException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MediaFolderPolicyTest {

    private final MediaFolderPolicy policy = new MediaFolderPolicy();

    @Test
    void adminCatalogueFoldersAreAdminOnly() {
        for (String folder : new String[] {"portfolio", "Portfolio", "/categories/", "category", "portfolio-covers", "portfolio/x"}) {
            assertThat(policy.authorize(folder, Role.ADMIN)).isNotBlank();
            assertThatThrownBy(() -> policy.authorize(folder, Role.PROFESSIONAL)).as(folder).isInstanceOf(UnauthorizedActionException.class);
            assertThatThrownBy(() -> policy.authorize(folder, Role.CUSTOMER)).as(folder).isInstanceOf(UnauthorizedActionException.class);
        }
    }

    @Test
    void professionalSubmissionsHaveTheirOwnNamespace() {
        assertThat(policy.authorize("pro-portfolio", Role.PROFESSIONAL)).isEqualTo("pro-portfolio");
        assertThat(policy.authorize("pro-portfolio/covers", Role.ADMIN)).isEqualTo("pro-portfolio/covers");
        assertThatThrownBy(() -> policy.authorize("pro-portfolio", Role.CUSTOMER)).isInstanceOf(UnauthorizedActionException.class);
        assertThat(policy.isTrackedCatalogueFolder("pro-portfolio")).as("professional uploads are not expired").isFalse();
        assertThat(policy.isTrackedCatalogueFolder("portfolio/x")).isTrue();
        assertThat(policy.isTrackedCatalogueFolder("categories")).isTrue();
    }

    @Test
    void offerImagesAreAdminOnlyAndTracked() {
        assertThat(policy.authorize("offers", Role.ADMIN)).isEqualTo("offers");
        assertThatThrownBy(() -> policy.authorize("offers", Role.CUSTOMER)).isInstanceOf(UnauthorizedActionException.class);
        assertThatThrownBy(() -> policy.authorize("offers/home", Role.PROFESSIONAL)).isInstanceOf(UnauthorizedActionException.class);
        assertThat(policy.isTrackedCatalogueFolder("offers")).isTrue();
    }

    @Test
    void otherWorkflowsStayOpenAndUnsafeNamesAreRejected() {

        assertThat(policy.authorize("avatars", Role.CUSTOMER)).isEqualTo("avatars");
        assertThat(policy.authorize(null, Role.CUSTOMER)).isEqualTo("uploads");
        assertThat(policy.isTrackedCatalogueFolder("avatars")).isFalse();
        for (String bad : new String[] {"../x", "a//b", "a b", "a/b/c/d/e", "ünï"}) {
            assertThatThrownBy(() -> policy.authorize(bad, Role.ADMIN)).as(bad).isInstanceOf(IllegalArgumentException.class);
        }
    }
}
