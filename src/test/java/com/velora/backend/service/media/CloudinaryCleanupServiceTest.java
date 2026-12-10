package com.velora.backend.service.media;

import com.velora.backend.config.MediaCleanupProperties;
import com.velora.backend.entity.media.CleanupStatus;
import com.velora.backend.entity.media.CloudinaryCleanupTask;
import com.velora.backend.exception.MediaUploadException;
import com.velora.backend.repository.media.CloudinaryCleanupTaskRepository;
import com.velora.backend.repository.portfolio.CategoryRepository;
import com.velora.backend.repository.portfolio.PortfolioItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CloudinaryCleanupServiceTest {

    @Mock private CloudinaryCleanupTaskRepository taskRepository;
    @Mock private com.velora.backend.repository.media.CloudinaryUploadRepository uploadRepository;
    @Mock private CategoryRepository categoryRepository;
    @Mock private PortfolioItemRepository portfolioItemRepository;
    @Mock private com.velora.backend.repository.offer.OfferRepository offerRepository;
    @Mock private MediaUploadService mediaUploadService; // never the real Cloudinary

    private final MediaCleanupProperties properties = new MediaCleanupProperties();
    private CloudinaryCleanupService service;

    @BeforeEach
    void setUp() {
        service = new CloudinaryCleanupService(taskRepository, uploadRepository, categoryRepository, portfolioItemRepository, offerRepository,
                mediaUploadService, properties);
    }

    private CloudinaryCleanupTask task(String id, int attempts) {
        return CloudinaryCleanupTask.builder().id(1L).publicId(id).attempts(attempts).nextAttemptAt(Instant.now()).build();
    }

    private void due(CloudinaryCleanupTask... tasks) {
        when(taskRepository.findByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAsc(
                eq(CleanupStatus.PENDING), any(), any())).thenReturn(List.of(tasks));
    }

    // --- enqueue ---------------------------------------------------------------------------------------

    @Test
    void enqueueIgnoresLegacyImagesWithoutPublicId() {
        service.enqueue(Arrays.asList(null, "", "  "));
        service.enqueue(null);

        verify(taskRepository, never()).save(any());
    }

    @Test
    void enqueueQueuesEachAssetOnlyOnce() {
        when(taskRepository.findByPublicIdIn(anyCollection()))
                .thenReturn(List.of(task("velora/a", 0)));

        service.enqueue(Arrays.asList("velora/a", "velora/b", "velora/b"));

        ArgumentCaptor<CloudinaryCleanupTask> saved = ArgumentCaptor.forClass(CloudinaryCleanupTask.class);
        verify(taskRepository).save(saved.capture());
        assertThat(saved.getValue().getPublicId()).isEqualTo("velora/b");
        assertThat(saved.getValue().getStatus()).isEqualTo(CleanupStatus.PENDING);
    }

    // --- processing ------------------------------------------------------------------------------------

    @Test
    void unreferencedAssetIsDestroyedAndTaskRemoved() {
        CloudinaryCleanupTask t = task("velora/a", 0);
        due(t);

        assertThat(service.processDue()).isEqualTo(1);

        verify(mediaUploadService).deleteImage("velora/a");
        verify(taskRepository).delete(t);
    }

    @Test
    void assetStillUsedByACategoryIsNotDestroyed() {
        CloudinaryCleanupTask t = task("velora/shared", 0);
        due(t);
        when(categoryRepository.existsByImagePublicId("velora/shared")).thenReturn(true);

        service.processDue();

        verify(mediaUploadService, never()).deleteImage(anyString());
        verify(taskRepository).delete(t);
    }

    @Test
    void assetStillUsedAsACoverOrGalleryImageIsNotDestroyed() {
        CloudinaryCleanupTask cover = task("velora/cover", 0);
        CloudinaryCleanupTask gallery = task("velora/gallery", 0);
        due(cover, gallery);
        when(portfolioItemRepository.existsByCoverImagePublicId("velora/cover")).thenReturn(true);
        when(portfolioItemRepository.existsByImagesImagePublicId("velora/gallery")).thenReturn(true);

        service.processDue();

        verify(mediaUploadService, never()).deleteImage(anyString());
    }

    @Test
    void failureKeepsTheTaskAndSchedulesARetryWithBackoff() {
        CloudinaryCleanupTask t = task("velora/a", 0);
        due(t);
        doThrow(new MediaUploadException("boom")).when(mediaUploadService).deleteImage("velora/a");
        Instant before = Instant.now();

        service.processDue();

        verify(taskRepository, never()).delete(any(CloudinaryCleanupTask.class));
        verify(taskRepository).save(t);
        assertThat(t.getAttempts()).isEqualTo(1);
        assertThat(t.getStatus()).isEqualTo(CleanupStatus.PENDING);
        assertThat(t.getLastError()).isEqualTo("boom");
        assertThat(t.getNextAttemptAt()).isAfter(before.plus(Duration.ofSeconds(30)));
    }

    @Test
    void givesUpAfterMaxAttempts() {
        CloudinaryCleanupTask t = task("velora/a", properties.getMaxAttempts() - 1);
        due(t);
        doThrow(new MediaUploadException("still down")).when(mediaUploadService).deleteImage("velora/a");

        service.processDue();

        assertThat(t.getStatus()).isEqualTo(CleanupStatus.FAILED);
        verify(taskRepository).save(t);
    }

    @Test
    void oneFailingTaskDoesNotStopTheRest() {
        CloudinaryCleanupTask bad = task("velora/bad", 0);
        CloudinaryCleanupTask good = task("velora/good", 0);
        due(bad, good);
        doThrow(new MediaUploadException("x")).when(mediaUploadService).deleteImage("velora/bad");

        service.processDue();

        verify(mediaUploadService).deleteImage("velora/good");
        verify(taskRepository).delete(good);
    }

    // --- unattached uploads ----------------------------------------------------------------------------

    private com.velora.backend.entity.media.CloudinaryUpload upload(String id) {
        return com.velora.backend.entity.media.CloudinaryUpload.builder().publicId(id).url("u").folder("velora/portfolio").build();
    }

    @Test
    void onlyManagedCatalogueUploadsAreTracked() {
        service.trackUpload("velora/portfolio/a", "u", "velora/portfolio", 1L);
        service.trackUpload("velora/avatars/a", "u", "velora/avatars", 1L);       // not a catalogue namespace
        service.trackUpload(null, "u", "velora/portfolio", 1L);

        ArgumentCaptor<com.velora.backend.entity.media.CloudinaryUpload> saved =
                ArgumentCaptor.forClass(com.velora.backend.entity.media.CloudinaryUpload.class);
        verify(uploadRepository).save(saved.capture());
        assertThat(saved.getValue().getPublicId()).isEqualTo("velora/portfolio/a");
    }

    @Test
    void attachingForgetsTheTrackedUpload() {
        var tracked = upload("velora/portfolio/a");
        when(uploadRepository.findByPublicIdIn(anyCollection())).thenReturn(List.of(tracked));

        service.markAttached(Arrays.asList("velora/portfolio/a", null));

        verify(uploadRepository).deleteAll(List.of(tracked));
    }

    @Test
    void expiredUnattachedUploadIsQueuedForDestruction() {
        var stale = upload("velora/portfolio/stale");
        when(uploadRepository.findByUploadedAtBeforeOrderByUploadedAtAsc(any(), any())).thenReturn(List.of(stale));

        assertThat(service.expireUnattachedUploads()).isEqualTo(1);

        verify(taskRepository).save(org.mockito.ArgumentMatchers.argThat(t -> t.getPublicId().equals("velora/portfolio/stale")));
        verify(uploadRepository).deleteAll(List.of(stale));
        verify(mediaUploadService, never()).deleteImage(anyString());   // destruction itself happens in processDue
    }

    @Test
    void expiredUploadThatIsInUseIsNeverQueued() {
        var late = upload("velora/portfolio/used");
        when(uploadRepository.findByUploadedAtBeforeOrderByUploadedAtAsc(any(), any())).thenReturn(List.of(late));
        when(portfolioItemRepository.existsByImagesImagePublicId("velora/portfolio/used")).thenReturn(true);

        assertThat(service.expireUnattachedUploads()).isZero();

        verify(taskRepository, never()).save(any());
        verify(uploadRepository).deleteAll(List.of(late));
    }

    @Test
    void ttlIsConfigurable() {
        properties.setUnattachedTtl(Duration.ofMinutes(5));
        service.expireUnattachedUploads();
        ArgumentCaptor<Instant> cutoff = ArgumentCaptor.forClass(Instant.class);
        verify(uploadRepository).findByUploadedAtBeforeOrderByUploadedAtAsc(cutoff.capture(), any());
        assertThat(cutoff.getValue()).isBefore(Instant.now().minus(Duration.ofMinutes(4)));
        assertThat(cutoff.getValue()).isAfter(Instant.now().minus(Duration.ofMinutes(6)));
    }

    @Test
    void backoffDoublesAndIsCapped() {

        assertThat(service.backoff(1)).isEqualTo(Duration.ofMinutes(1));
        assertThat(service.backoff(2)).isEqualTo(Duration.ofMinutes(2));
        assertThat(service.backoff(4)).isEqualTo(Duration.ofMinutes(8));
        assertThat(service.backoff(30)).isEqualTo(properties.getMaxBackoff());
        assertThat(Set.of(service.backoff(1), service.backoff(2))).hasSize(2);
    }
}
