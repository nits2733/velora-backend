package com.velora.backend.service.media;

import com.velora.backend.repository.offer.OfferRepository;
import com.velora.backend.config.MediaCleanupProperties;
import com.velora.backend.entity.media.CleanupStatus;
import com.velora.backend.entity.media.CloudinaryCleanupTask;
import com.velora.backend.dto.media.MediaCleanupStatusResponse;
import com.velora.backend.entity.media.CloudinaryUpload;
import com.velora.backend.repository.media.CloudinaryCleanupTaskRepository;
import com.velora.backend.repository.media.CloudinaryUploadRepository;
import com.velora.backend.repository.portfolio.CategoryRepository;
import com.velora.backend.repository.portfolio.PortfolioItemRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Reliable destruction of Cloudinary assets that no record uses any more.
 * <ul>
 *   <li>{@link #enqueue} runs <b>inside</b> the business transaction, so the task exists exactly when the change
 *       that orphaned the asset commits - nothing is destroyed for a transaction that rolls back.</li>
 *   <li>{@link #processDue} runs later (scheduler), after commit. It re-checks that no category, cover or gallery
 *       image still references the id (shared-asset protection), destroys it, and on failure retries with
 *       exponential backoff until {@code maxAttempts}, then parks the task as FAILED.</li>
 *   <li>{@code public_id} is unique in the queue, so an asset is queued once however often it is released.</li>
 * </ul>
 * A Cloudinary failure never touches the business data: it only moves a queue row forward.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CloudinaryCleanupService {

    private final CloudinaryCleanupTaskRepository taskRepository;
    private final CloudinaryUploadRepository uploadRepository;
    private final CategoryRepository categoryRepository;
    private final PortfolioItemRepository portfolioItemRepository;
    private final OfferRepository offerRepository;
    private final MediaUploadService mediaUploadService;
    private final MediaCleanupProperties properties;

    /** Queues the given public ids (nulls/blanks ignored - legacy images have none). Joins the caller's transaction. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueue(Collection<String> publicIds) {
        Set<String> wanted = publicIds == null ? Set.of() : publicIds.stream()
                .filter(id -> id != null && !id.isBlank())
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (wanted.isEmpty()) {
            return;
        }
        Set<String> alreadyQueued = taskRepository.findByPublicIdIn(wanted).stream()
                .map(CloudinaryCleanupTask::getPublicId).collect(Collectors.toSet());
        Instant now = Instant.now();
        for (String id : wanted) {
            if (!alreadyQueued.contains(id)) {
                taskRepository.save(CloudinaryCleanupTask.builder().publicId(id).nextAttemptAt(now).build());
            }
        }
    }

    /** Records a fresh upload into an admin-managed folder so it can be expired if it is never attached. */
    @Transactional
    public void trackUpload(String publicId, String url, String folder, Long uploadedBy) {
        if (publicId == null || !CloudinaryAssetResolver.isManaged(publicId)
                || !uploadRepository.findByPublicIdIn(List.of(publicId)).isEmpty()) {
            return;
        }
        uploadRepository.save(CloudinaryUpload.builder().publicId(publicId).url(url).folder(folder)
                .uploadedBy(uploadedBy).build());
    }

    /** The assets were saved on a record: they are no longer "unattached uploads". Joins the caller's transaction. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void markAttached(Collection<String> publicIds) {
        Set<String> ids = publicIds == null ? Set.of() : publicIds.stream()
                .filter(id -> id != null && !id.isBlank()).collect(Collectors.toSet());
        if (!ids.isEmpty()) {
            uploadRepository.deleteAll(uploadRepository.findByPublicIdIn(ids));
        }
    }

    /**
     * Uploads still unattached after {@code unattachedTtl}: if something references one after all, it is simply
     * forgotten; otherwise it is handed to the cleanup queue (which re-checks references before destroying, and
     * retries). Returns how many uploads were queued for destruction.
     */
    @Transactional
    public int expireUnattachedUploads() {
        Instant cutoff = Instant.now().minus(properties.getUnattachedTtl());
        List<CloudinaryUpload> expired = uploadRepository.findByUploadedAtBeforeOrderByUploadedAtAsc(
                cutoff, PageRequest.of(0, Math.max(1, properties.getBatchSize())));
        List<String> toDestroy = expired.stream().map(CloudinaryUpload::getPublicId)
                .filter(id -> !isReferenced(id)).toList();
        enqueue(toDestroy);
        uploadRepository.deleteAll(expired);
        if (!expired.isEmpty()) {
            log.info("Unattached Cloudinary uploads past expiry: {} checked, {} queued for destruction, {} found in use",
                    expired.size(), toDestroy.size(), expired.size() - toDestroy.size());
        }
        return toDestroy.size();
    }

    @Transactional(readOnly = true)
    public MediaCleanupStatusResponse status() {
        return new MediaCleanupStatusResponse(uploadRepository.count(),
                taskRepository.countByStatus(CleanupStatus.PENDING), taskRepository.countByStatus(CleanupStatus.FAILED));
    }

    /** Whether any record still points at this asset. */
    public boolean isReferenced(String publicId) {
        return categoryRepository.existsByImagePublicId(publicId)
                || offerRepository.existsByImagePublicId(publicId)
                || portfolioItemRepository.existsByCoverImagePublicId(publicId)
                || portfolioItemRepository.existsByImagesImagePublicId(publicId);
    }

    /** One sweep over the due tasks. Not transactional: each outcome is saved on its own. Returns tasks handled. */
    public int processDue() {
        List<CloudinaryCleanupTask> due = taskRepository.findByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAsc(
                CleanupStatus.PENDING, Instant.now(), PageRequest.of(0, Math.max(1, properties.getBatchSize())));
        due.forEach(this::processOne);
        return due.size();
    }

    private void processOne(CloudinaryCleanupTask task) {
        try {
            if (isReferenced(task.getPublicId())) {
                log.info("Skipping Cloudinary cleanup of {}: still referenced", task.getPublicId());
                taskRepository.delete(task);
                return;
            }
            mediaUploadService.deleteImage(task.getPublicId());
            taskRepository.delete(task);
            log.info("Destroyed Cloudinary asset {}", task.getPublicId());
        } catch (Exception e) {
            recordFailure(task, e);
        }
    }

    private void recordFailure(CloudinaryCleanupTask task, Exception e) {
        int attempts = task.getAttempts() + 1;
        task.setAttempts(attempts);
        task.setLastError(truncate(e.getMessage()));
        task.setUpdatedAt(Instant.now());
        if (attempts >= properties.getMaxAttempts()) {
            task.setStatus(CleanupStatus.FAILED);
            log.error("Giving up destroying Cloudinary asset {} after {} attempts: {}", task.getPublicId(), attempts, e.getMessage());
        } else {
            task.setNextAttemptAt(Instant.now().plus(backoff(attempts)));
            log.warn("Cloudinary cleanup of {} failed (attempt {}); will retry: {}", task.getPublicId(), attempts, e.getMessage());
        }
        try {
            taskRepository.save(task);
        } catch (RuntimeException saveFailure) {
            log.error("Could not record cleanup failure for {}: {}", task.getPublicId(), saveFailure.getMessage());
        }
    }

    Duration backoff(int attempts) {
        long factor = 1L << Math.min(Math.max(attempts - 1, 0), 20);
        Duration delay = properties.getInitialBackoff().multipliedBy(factor);
        return delay.compareTo(properties.getMaxBackoff()) > 0 ? properties.getMaxBackoff() : delay;
    }

    private static String truncate(String message) {
        if (message == null) {
            return null;
        }
        return message.length() <= 500 ? message : message.substring(0, 500);
    }
}
