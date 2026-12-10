package com.velora.backend.repository.media;

import com.velora.backend.entity.media.CloudinaryUpload;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface CloudinaryUploadRepository extends JpaRepository<CloudinaryUpload, Long> {

    List<CloudinaryUpload> findByPublicIdIn(Collection<String> publicIds);

    List<CloudinaryUpload> findByUploadedAtBeforeOrderByUploadedAtAsc(Instant cutoff, Pageable page);
}
