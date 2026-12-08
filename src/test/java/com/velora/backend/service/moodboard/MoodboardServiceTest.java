package com.velora.backend.service.moodboard;

import com.velora.backend.dto.moodboard.MoodboardResponse;
import com.velora.backend.entity.moodboard.MoodboardItem;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.repository.moodboard.MoodboardItemRepository;
import com.velora.backend.repository.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MoodboardServiceTest {

    @Mock private MoodboardItemRepository itemRepository;
    @Mock private UserRepository userRepository;
    @InjectMocks private MoodboardService service;

    private User user;

    @BeforeEach
    void setUp() {
        user = User.builder().id(5L).build();
    }

    private MoodboardItem saved(String key, String item) {
        return MoodboardItem.builder().user(user).moodboardKey(key).itemKey(item).build();
    }

    @Test
    void listGroupsItemsByMoodboardInTheOrderTheyWereSaved() {
        when(itemRepository.findByUserIdOrderByIdAsc(5L)).thenReturn(List.of(
                saved("japandi", "wood:cedar"), saved("luxe", "stone:marble"), saved("japandi", "walls:limewash")));

        var response = service.list(5L);

        assertThat(response.moodboards()).containsExactly(
                new MoodboardResponse("japandi", List.of("wood:cedar", "walls:limewash")),
                new MoodboardResponse("luxe", List.of("stone:marble")));
    }

    @Test
    void replaceAddsNewItemsAndRemovesTheOnesThatAreGone() {
        MoodboardItem cedar = saved("japandi", "wood:cedar");
        MoodboardItem oak = saved("japandi", "wood:oak");
        when(userRepository.findById(5L)).thenReturn(Optional.of(user));
        when(itemRepository.findByUserIdAndMoodboardKeyOrderByIdAsc(5L, "japandi")).thenReturn(List.of(cedar, oak));

        var response = service.replace(5L, "japandi", List.of("wood:oak", "walls:limewash"));

        assertThat(response.items()).containsExactly("wood:oak", "walls:limewash");
        verify(itemRepository).deleteAll(List.of(cedar));
        ArgumentCaptor<MoodboardItem> added = ArgumentCaptor.forClass(MoodboardItem.class);
        verify(itemRepository).save(added.capture());
        assertThat(added.getValue().getItemKey()).isEqualTo("walls:limewash");
        assertThat(added.getValue().getUser()).isSameAs(user);
    }

    @Test
    void replacingWithTheSameItemsChangesNothing() {
        when(userRepository.findById(5L)).thenReturn(Optional.of(user));
        when(itemRepository.findByUserIdAndMoodboardKeyOrderByIdAsc(5L, "japandi"))
                .thenReturn(new ArrayList<>(List.of(saved("japandi", "wood:cedar"))));

        service.replace(5L, "japandi", List.of("wood:cedar", "wood:cedar"));

        verify(itemRepository, never()).deleteAll(anyList());
        verify(itemRepository, never()).save(any());
    }

    @Test
    void anEmptyListClearsTheMoodboard() {
        MoodboardItem cedar = saved("japandi", "wood:cedar");
        when(userRepository.findById(5L)).thenReturn(Optional.of(user));
        when(itemRepository.findByUserIdAndMoodboardKeyOrderByIdAsc(5L, "japandi")).thenReturn(List.of(cedar));

        assertThat(service.replace(5L, "japandi", List.of()).items()).isEmpty();
        verify(itemRepository).deleteAll(List.of(cedar));
    }

    @Test
    void rejectsABadMoodboardNameOrItem() {
        assertThatThrownBy(() -> service.replace(5L, "Japandi Style", List.of("wood:cedar"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.replace(5L, "japandi", List.of("bad item!"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.replace(5L, "japandi", List.of(""))).isInstanceOf(IllegalArgumentException.class);
        verify(itemRepository, never()).save(any());
    }

    @Test
    void rejectsMoreThanTheLimit() {
        List<String> many = new ArrayList<>();
        for (int i = 0; i <= MoodboardService.MAX_ITEMS; i++) many.add("item-" + i);

        assertThatThrownBy(() -> service.replace(5L, "japandi", many)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("200");
    }

    @Test
    void replaceFailsForAnUnknownUser() {
        when(userRepository.findById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.replace(9L, "japandi", List.of("wood:cedar"))).isInstanceOf(ResourceNotFoundException.class);
    }
}
