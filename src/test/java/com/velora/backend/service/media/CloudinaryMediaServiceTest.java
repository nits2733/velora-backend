package com.velora.backend.service.media;

import com.cloudinary.Cloudinary;
import com.cloudinary.Uploader;
import com.velora.backend.dto.media.MediaUploadResponse;
import com.velora.backend.exception.MediaUploadException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.io.IOException;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CloudinaryMediaServiceTest {

    @Mock
    private Cloudinary cloudinary;

    @Mock
    private Uploader uploader;

    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0, 0, 0, 0, 0, 0, 0, 0, 0};
    private static final byte[] WEBP = {'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P'};

    private CloudinaryMediaService mediaService;

    @BeforeEach
    void setUp() {
        com.velora.backend.config.MediaUploadProperties properties = new com.velora.backend.config.MediaUploadProperties();
        mediaService = new CloudinaryMediaService(cloudinary, properties);
    }

    @Test
    void uploadImageSuccessfullyUploadsValidJpeg() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "living-room.jpg",
                "image/jpeg",
                JPEG
        );

        when(cloudinary.uploader()).thenReturn(uploader);
        when(uploader.upload(any(byte[].class), anyMap())).thenReturn(Map.of(
                "secure_url", "https://res.cloudinary.com/velora/image/upload/v123/living-room.jpg",
                "public_id", "velora/portfolio/living-room-123",
                "format", "jpg",
                "bytes", 1024L,
                "width", 1920,
                "height", 1080
        ));

        MediaUploadResponse response = mediaService.uploadImage(file, "portfolio");

        assertThat(response).isNotNull();
        assertThat(response.secureUrl()).isEqualTo("https://res.cloudinary.com/velora/image/upload/v123/living-room.jpg");
        assertThat(response.publicId()).isEqualTo("velora/portfolio/living-room-123");
        assertThat(response.format()).isEqualTo("jpg");
        assertThat(response.width()).isEqualTo(1920);
        assertThat(response.height()).isEqualTo(1080);
    }

    @Test
    void uploadImageRejectsEmptyFile() {
        MockMultipartFile emptyFile = new MockMultipartFile("file", "empty.jpg", "image/jpeg", new byte[0]);

        assertThatThrownBy(() -> mediaService.uploadImage(emptyFile, "portfolio"))
                .isInstanceOf(MediaUploadException.class)
                .hasMessageContaining("Please select a valid non-empty file");
    }

    @Test
    void uploadImageRejectsDisallowedContentType() {
        MockMultipartFile pdfFile = new MockMultipartFile(
                "file",
                "document.pdf",
                "application/pdf",
                "%PDF-1.4 dummy".getBytes()
        );

        assertThatThrownBy(() -> mediaService.uploadImage(pdfFile, "documents"))
                .isInstanceOf(MediaUploadException.class)
                .hasMessageContaining("Invalid file type 'application/pdf'")
                .hasMessageContaining("Only JPEG, PNG, and WebP images are allowed");
    }

    @Test
    void uploadImageRejectsOversizedFile() {
        byte[] largeBytes = new byte[11 * 1024 * 1024]; // 11 MB
        MockMultipartFile largeFile = new MockMultipartFile(
                "file",
                "giant.png",
                "image/png",
                largeBytes
        );

        assertThatThrownBy(() -> mediaService.uploadImage(largeFile, "uploads"))
                .isInstanceOf(MediaUploadException.class)
                .hasMessageContaining("exceeds maximum permitted limit of 10MB");
    }

    @Test
    void uploadImageWrapsCloudinaryExceptionsSafely() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "photo.webp",
                "image/webp",
                WEBP
        );

        when(cloudinary.uploader()).thenReturn(uploader);
        when(uploader.upload(any(byte[].class), anyMap())).thenThrow(new RuntimeException("Cloudinary API unavailable"));

        assertThatThrownBy(() -> mediaService.uploadImage(file, "avatars"))
                .isInstanceOf(MediaUploadException.class)
                .hasMessageContaining("Failed to upload media to cloud storage");
    }

    // ---------- public validate() ----------

    @Test
    void validateRejectsEmptyFile() {
        MockMultipartFile emptyFile = new MockMultipartFile("file", "empty.jpg", "image/jpeg", new byte[0]);

        assertThatThrownBy(() -> mediaService.validate(emptyFile))
                .isInstanceOf(MediaUploadException.class)
                .hasMessageContaining("Please select a valid non-empty file");
    }

    @Test
    void validateRejectsDisallowedContentType() {
        MockMultipartFile pdf = new MockMultipartFile("file", "document.pdf", "application/pdf", "%PDF-1.4".getBytes());

        assertThatThrownBy(() -> mediaService.validate(pdf))
                .isInstanceOf(MediaUploadException.class)
                .hasMessageContaining("Invalid file type 'application/pdf'");
    }

    @Test
    void validateRejectsOversizedFile() {
        MockMultipartFile large = new MockMultipartFile("file", "giant.png", "image/png", new byte[11 * 1024 * 1024]);

        assertThatThrownBy(() -> mediaService.validate(large))
                .isInstanceOf(MediaUploadException.class)
                .hasMessageContaining("exceeds maximum permitted limit of 10MB");
    }

    @Test
    void validateAcceptsValidFileWithoutTouchingCloudinary() {
        MockMultipartFile ok = new MockMultipartFile("file", "room.jpg", "image/jpeg", JPEG);

        org.assertj.core.api.Assertions.assertThatCode(() -> mediaService.validate(ok)).doesNotThrowAnyException();

        org.mockito.Mockito.verifyNoInteractions(cloudinary, uploader);
    }

    @Test
    void uploadImageStillValidatesFirst() {
        MockMultipartFile pdf = new MockMultipartFile("file", "document.pdf", "application/pdf", "%PDF".getBytes());

        assertThatThrownBy(() -> mediaService.uploadImage(pdf, "x")).isInstanceOf(MediaUploadException.class);

        org.mockito.Mockito.verifyNoInteractions(cloudinary);
    }

    @Test
    void uploadImageBytesRejectsNullBytes() {
        assertThatThrownBy(() -> mediaService.uploadImageBytes(null, "image/jpeg", "vision/input"))
                .isInstanceOf(MediaUploadException.class);
    }

    @Test
    void uploadImageBytesRejectsEmptyBytes() {
        assertThatThrownBy(() -> mediaService.uploadImageBytes(new byte[0], "image/jpeg", "vision/input"))
                .isInstanceOf(MediaUploadException.class);
    }

    @Test
    void uploadRejectsSpoofedContentType() {
        MockMultipartFile fake = new MockMultipartFile("file", "x.jpg", "image/jpeg", "%PDF-1.4 not an image".getBytes());

        assertThatThrownBy(() -> mediaService.uploadImage(fake, "x"))
                .isInstanceOf(MediaUploadException.class).hasMessageContaining("not a valid");
        org.mockito.Mockito.verifyNoInteractions(cloudinary);
    }

    @Test
    void uploadRejectsOversizedFile() {
        com.velora.backend.config.MediaUploadProperties small = new com.velora.backend.config.MediaUploadProperties();
        small.setMaxFileSize(5);
        CloudinaryMediaService strict = new CloudinaryMediaService(cloudinary, small);

        assertThatThrownBy(() -> strict.uploadImage(new MockMultipartFile("file", "a.jpg", "image/jpeg", JPEG), "x"))
                .isInstanceOf(MediaUploadException.class).hasMessageContaining("exceeds");
    }

    @Test
    void deleteImageDestroysTheAssetOnCloudinary() throws Exception {
        when(cloudinary.uploader()).thenReturn(uploader);
        when(uploader.destroy(org.mockito.ArgumentMatchers.eq("velora/portfolio/a"), anyMap()))
                .thenReturn(Map.of("result", "ok"));

        mediaService.deleteImage("velora/portfolio/a");

        verify(uploader).destroy(org.mockito.ArgumentMatchers.eq("velora/portfolio/a"), anyMap());
    }

    @Test
    void deleteImageTreatsAnAlreadyMissingAssetAsDone() throws Exception {
        when(cloudinary.uploader()).thenReturn(uploader);
        when(uploader.destroy(any(), anyMap())).thenReturn(Map.of("result", "not found"));

        mediaService.deleteImage("velora/portfolio/gone");
    }

    @Test
    void deleteImageReportsFailuresSoTheyCanBeRetried() throws Exception {
        when(cloudinary.uploader()).thenReturn(uploader);
        when(uploader.destroy(any(), anyMap())).thenThrow(new IOException("network"));

        assertThatThrownBy(() -> mediaService.deleteImage("velora/portfolio/a")).isInstanceOf(MediaUploadException.class);
    }

    @Test
    void deleteImageRefusesAssetsOutsideTheAppFolder() {
        assertThatThrownBy(() -> mediaService.deleteImage("samples/cat")).isInstanceOf(MediaUploadException.class);
        assertThatThrownBy(() -> mediaService.deleteImage("velora/avatars/a")).isInstanceOf(MediaUploadException.class);
        assertThatThrownBy(() -> mediaService.deleteImage("velora/vision/results/a")).isInstanceOf(MediaUploadException.class);
        assertThatThrownBy(() -> mediaService.deleteImage(null)).isInstanceOf(MediaUploadException.class);
        org.mockito.Mockito.verifyNoInteractions(cloudinary);
    }
}
