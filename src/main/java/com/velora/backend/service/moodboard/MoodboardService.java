package com.velora.backend.service.moodboard;

import com.velora.backend.dto.moodboard.MoodboardResponse;
import com.velora.backend.dto.moodboard.MoodboardsResponse;
import com.velora.backend.entity.moodboard.MoodboardItem;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.repository.moodboard.MoodboardItemRepository;
import com.velora.backend.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** A customer moodboards: saved materials, palette picks and designs, kept with the account so they survive a reinstall. */
@Service
@RequiredArgsConstructor
public class MoodboardService {

    static final int MAX_ITEMS = 200;
    private static final Pattern KEY = Pattern.compile("^[a-z0-9][a-z0-9-]{0,59}$");
    private static final Pattern ITEM = Pattern.compile("^[a-z0-9][a-z0-9:_.-]{0,119}$");

    private final MoodboardItemRepository itemRepository;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public MoodboardsResponse list(Long userId) {
        Map<String, List<String>> byKey = new LinkedHashMap<>();
        for (MoodboardItem item : itemRepository.findByUserIdOrderByIdAsc(userId)) {
            byKey.computeIfAbsent(item.getMoodboardKey(), k -> new ArrayList<>()).add(item.getItemKey());
        }
        return new MoodboardsResponse(byKey.entrySet().stream().map(e -> new MoodboardResponse(e.getKey(), e.getValue())).toList());
    }

    /**
     * Makes the moodboard hold exactly these items. It removes what is gone and adds what is new, rather than deleting
     * everything first, so a repeat of the same list changes nothing and never trips the uniqueness rule.
     */
    @Transactional
    public MoodboardResponse replace(Long userId, String key, List<String> requested) {
        if (!KEY.matcher(key).matches()) {
            throw new IllegalArgumentException("Moodboard name must be lower-case letters, digits and hyphens, up to 60 characters");
        }
        Set<String> wanted = new LinkedHashSet<>();
        for (String raw : requested) {
            String item = raw == null ? "" : raw.trim();
            if (!ITEM.matcher(item).matches()) {
                throw new IllegalArgumentException("Invalid moodboard item: " + raw);
            }
            wanted.add(item);
        }
        if (wanted.size() > MAX_ITEMS) {
            throw new IllegalArgumentException("A moodboard can hold up to " + MAX_ITEMS + " items");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        List<MoodboardItem> existing = itemRepository.findByUserIdAndMoodboardKeyOrderByIdAsc(userId, key);

        List<MoodboardItem> gone = existing.stream().filter(i -> !wanted.contains(i.getItemKey())).toList();
        if (!gone.isEmpty()) {
            itemRepository.deleteAll(gone);
        }
        Set<String> kept = new LinkedHashSet<>();
        existing.stream().filter(i -> wanted.contains(i.getItemKey())).forEach(i -> kept.add(i.getItemKey()));
        Instant now = Instant.now();
        for (String item : wanted) {
            if (!kept.contains(item)) {
                itemRepository.save(MoodboardItem.builder().user(user).moodboardKey(key).itemKey(item).createdAt(now).build());
            }
        }
        return new MoodboardResponse(key, List.copyOf(wanted));
    }
}
