package com.velora.backend.service.media;

import com.cloudinary.Cloudinary;
import com.velora.backend.service.upload.FileStorageService;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ImageUrlPolicyTest {

    private static ImageUrlPolicy cloudinaryPolicy() {
        FileStorageService storage = mock(FileStorageService.class);
        when(storage.isRemote()).thenReturn(true);
        return new ImageUrlPolicy(storage, new Cloudinary("cloudinary://k:s@mycloud"), "http://localhost:8080/files");
    }

    private static ImageUrlPolicy localPolicy() {
        FileStorageService storage = mock(FileStorageService.class);
        when(storage.isRemote()).thenReturn(false);
        return new ImageUrlPolicy(storage, new Cloudinary("cloudinary://k:s@mycloud"), "http://localhost:8080/files");
    }

    @Test
    void ownCloudinaryImagesAndEmptyValuesPass() {
        ImageUrlPolicy policy = cloudinaryPolicy();
        assertThatCode(() -> policy.requireOwnImage("https://res.cloudinary.com/mycloud/image/upload/v1/velora/inspiration/a1.jpg", "f"))
                .doesNotThrowAnyException();
        assertThatCode(() -> policy.requireOwnImage(null, "f")).doesNotThrowAnyException();
        assertThatCode(() -> policy.requireOwnImage("  ", "f")).doesNotThrowAnyException();
    }

    @Test
    void everythingElseIsRejected() {
        ImageUrlPolicy policy = cloudinaryPolicy();
        for (String bad : new String[]{
                "javascript:alert(1)", "data:text/html;base64,AAAA", "http://res.cloudinary.com/mycloud/image/upload/a.jpg",
                "https://attacker.example/pixel.gif", "https://res.cloudinary.com/othercloud/image/upload/a.jpg",
                "https://res.cloudinary.com.evil.example/mycloud/image/upload/a.jpg",
                "https://user:pw@res.cloudinary.com/mycloud/image/upload/a.jpg",
                "https://res.cloudinary.com/mycloud/image/upload/", "https://res.cloudinary.com/mycloud/image/upload/a b.jpg",
                "https://res.cloudinary.com/mycloud/image/upload/a.jpg?x=<script>", "/files/a.jpg"}) {
            assertThatThrownBy(() -> policy.requireOwnImage(bad, "inspirationImageUrls"))
                    .as(bad).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("inspirationImageUrls");
        }
    }

    @Test
    void withoutCloudinaryOnlyTheLocalFilesUrlIsAccepted() {
        ImageUrlPolicy policy = localPolicy();
        assertThatCode(() -> policy.requireOwnImage("http://localhost:8080/files/avatars/x.jpg", "f")).doesNotThrowAnyException();
        assertThatThrownBy(() -> policy.requireOwnImage("https://res.cloudinary.com/mycloud/image/upload/a.jpg", "f"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> policy.requireOwnImage("http://localhost:8080/files/../etc/passwd", "f"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
