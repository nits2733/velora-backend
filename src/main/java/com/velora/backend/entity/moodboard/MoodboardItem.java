package com.velora.backend.entity.moodboard;

import com.velora.backend.entity.user.User;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** One saved choice on a customer moodboard, such as a wood finish, a palette colour or a design. */
@Entity
@Table(name = "moodboard_items")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MoodboardItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "moodboard_key", nullable = false, length = 60)
    private String moodboardKey;

    @Column(name = "item_key", nullable = false, length = 120)
    private String itemKey;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
