package com.velora.backend.repository.media;

import com.velora.backend.entity.media.CleanupStatus;
import com.velora.backend.entity.media.CloudinaryCleanupTask;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface CloudinaryCleanupTaskRepository extends JpaRepository<CloudinaryCleanupTask, Long> {

    long countByStatus(CleanupStatus status);

    List<CloudinaryCleanupTask> findByPublicIdIn(Collection<String> publicIds);

    List<CloudinaryCleanupTask> findByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAsc(
            CleanupStatus status, Instant now, Pageable page);
}
