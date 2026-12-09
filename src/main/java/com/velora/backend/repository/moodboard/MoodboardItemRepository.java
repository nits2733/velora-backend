package com.velora.backend.repository.moodboard;

import com.velora.backend.entity.moodboard.MoodboardItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MoodboardItemRepository extends JpaRepository<MoodboardItem, Long> {
    List<MoodboardItem> findByUserIdOrderByIdAsc(Long userId);

    long deleteByUserId(Long userId);

    List<MoodboardItem> findByUserIdAndMoodboardKeyOrderByIdAsc(Long userId, String moodboardKey);
}
