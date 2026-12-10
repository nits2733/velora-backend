package com.velora.backend.entity.media;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** An upload into an admin-managed folder that has not been attached to a record yet (deleted once it is). */
@Entity
@Table(name = "cloudinary_uploads")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CloudinaryUpload {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "public_id", nullable = false, length = 500, unique = true)
    private String publicId;

    @Column(nullable = false, length = 1000)
    private String url;

    @Column(nullable = false, length = 200)
    private String folder;

    @Column(name = "uploaded_by")
    private Long uploadedBy;

    @Builder.Default
    @Column(name = "uploaded_at", nullable = false)
    private Instant uploadedAt = Instant.now();
}
