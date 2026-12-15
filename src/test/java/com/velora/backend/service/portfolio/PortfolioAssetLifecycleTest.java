package com.velora.backend.service.portfolio;

import com.velora.backend.dto.portfolio.PortfolioItemResponse;
import com.velora.backend.dto.portfolio.SavePortfolioItemRequest;
import com.velora.backend.entity.portfolio.Category;
import com.velora.backend.entity.portfolio.PortfolioItem;
import com.velora.backend.entity.portfolio.PortfolioItemImage;
import com.velora.backend.entity.portfolio.PortfolioStatus;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.mapper.portfolio.PortfolioItemMapper;
import com.velora.backend.repository.booking.BookingRepository;
import com.velora.backend.repository.portfolio.CategoryRepository;
import com.velora.backend.repository.portfolio.PortfolioItemRepository;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.service.media.CloudinaryCleanupService;
import com.velora.backend.service.media.MediaTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import static com.velora.backend.service.media.MediaTestSupport.url;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Which Cloudinary assets a portfolio write releases for destruction (the destruction itself is queued, not done). */
@ExtendWith(MockitoExtension.class)
class PortfolioAssetLifecycleTest {

    @Mock private PortfolioItemRepository portfolioItemRepository;
    @Mock private UserRepository userRepository;
    @Mock private CategoryRepository categoryRepository;
    @Mock private BookingRepository bookingRepository;
    @Mock private CloudinaryCleanupService cleanupService;

    private PortfolioItemService service;
    private final Category kitchen = Category.builder().id(8L).name("Kitchen").build();

    @BeforeEach
    void setUp() {
        service = new PortfolioItemService(org.mockito.Mockito.mock(com.velora.backend.service.media.ImageUrlPolicy.class), portfolioItemRepository, new PortfolioItemMapper(), userRepository,
                categoryRepository, bookingRepository, MediaTestSupport.resolver(), cleanupService);
        lenient().when(categoryRepository.findById(8L)).thenReturn(Optional.of(kitchen));
        lenient().when(portfolioItemRepository.save(any(PortfolioItem.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private SavePortfolioItemRequest withImages(String... urls) {
        return new SavePortfolioItemRequest("T", null, 8L, null, null, null, PortfolioStatus.ACTIVE,
                List.of(urls), null, null, null, null, null, null, null);
    }

    /** An existing item whose gallery is the given public ids (null = a legacy image). */
    private PortfolioItem existing(String... publicIds) {
        PortfolioItem item = PortfolioItem.builder().id(1L).title("T").category(kitchen).build();
        for (int i = 0; i < publicIds.length; i++) {
            String url = publicIds[i] == null ? "https://legacy.example/" + i + ".jpg" : url(publicIds[i]);
            item.getImages().add(PortfolioItemImage.builder().portfolioItem(item).imageUrl(url)
                    .imagePublicId(publicIds[i]).sortOrder(i).build());
        }
        if (publicIds.length > 0) {
            item.setCoverImageUrl(item.getImages().get(0).getImageUrl());
            item.setCoverImagePublicId(publicIds[0]);
        }
        when(portfolioItemRepository.findById(1L)).thenReturn(Optional.of(item));
        return item;
    }

    @SuppressWarnings("unchecked")
    private Collection<String> released() {
        ArgumentCaptor<Collection<String>> captor = ArgumentCaptor.forClass(Collection.class);
        verify(cleanupService).enqueue(captor.capture());
        return captor.getValue();
    }

    @Test
    void publicIdsAreDerivedAndPersistedForCoverAndGallery() {
        PortfolioItemResponse created = service.createAsAdmin(null,
                withImages(url("velora/portfolio/a"), url("velora/portfolio/b"), "https://legacy.example/x.jpg"));

        assertThat(created.coverImagePublicId()).isEqualTo("velora/portfolio/a");
        assertThat(created.imageAssets()).extracting(PortfolioItemResponse.ImageAsset::publicId)
                .containsExactly("velora/portfolio/a", "velora/portfolio/b", null);
        assertThat(created.imageAssets()).extracting(PortfolioItemResponse.ImageAsset::sortOrder).containsExactly(0, 1, 2);
        assertThat(released()).isEmpty();
    }

    @Test
    void replacingTheCoverReleasesOnlyTheOldCover() {
        existing("velora/portfolio/old", "velora/portfolio/keep");

        service.updateAsAdmin(1L, null, withImages(url("velora/portfolio/new"), url("velora/portfolio/keep")));

        assertThat(released()).containsExactly("velora/portfolio/old");
    }

    @Test
    void removingAGalleryImageReleasesIt() {
        existing("velora/portfolio/a", "velora/portfolio/b", "velora/portfolio/c");

        service.updateAsAdmin(1L, null, withImages(url("velora/portfolio/a"), url("velora/portfolio/c")));

        assertThat(released()).containsExactly("velora/portfolio/b");
    }

    @Test
    void reorderingTheGalleryReleasesNothing() {
        PortfolioItem item = existing("velora/portfolio/a", "velora/portfolio/b");

        service.updateAsAdmin(1L, null, withImages(url("velora/portfolio/b"), url("velora/portfolio/a")));

        assertThat(released()).isEmpty();
        assertThat(item.getCoverImagePublicId()).isEqualTo("velora/portfolio/b");
    }

    @Test
    void legacyImagesAreNeverReleased() {
        existing(null, null);

        service.updateAsAdmin(1L, null, withImages("https://legacy.example/new.jpg"));

        assertThat(released()).isEmpty();
    }

    @Test
    void clearingTheGalleryReleasesEverything() {
        existing("velora/portfolio/a", "velora/portfolio/b");

        service.updateAsAdmin(1L, null, new SavePortfolioItemRequest("T", null, 8L, null, null, null));

        assertThat(released()).containsExactlyInAnyOrder("velora/portfolio/a", "velora/portfolio/b");
    }

    @Test
    void deletingAnItemReleasesCoverAndGalleryAfterTheDelete() {
        PortfolioItem item = existing("velora/portfolio/a", "velora/portfolio/b");
        when(bookingRepository.existsByPortfolioItemId(1L)).thenReturn(false);

        service.deleteAsAdmin(1L);

        var order = org.mockito.Mockito.inOrder(portfolioItemRepository, cleanupService);
        order.verify(portfolioItemRepository).delete(item);
        order.verify(cleanupService).enqueue(org.mockito.ArgumentMatchers.argThat((Collection<String> ids) ->
                ids.size() == 2 && ids.contains("velora/portfolio/a") && ids.contains("velora/portfolio/b")));
    }

    @Test
    void aBlockedDeleteReleasesNothing() {
        existing("velora/portfolio/a");
        when(bookingRepository.existsByPortfolioItemId(1L)).thenReturn(true);

        assertThatThrownBy(() -> service.deleteAsAdmin(1L)).isInstanceOf(InvalidStateTransitionException.class);

        verify(cleanupService, never()).enqueue(any());
        verify(portfolioItemRepository, never()).delete(any(PortfolioItem.class));
    }

    @Test
    void anExplicitPublicIdThatDoesNotMatchTheUrlIsRejected() {
        SavePortfolioItemRequest request = new SavePortfolioItemRequest("T", null, 8L, null, null, null,
                PortfolioStatus.ACTIVE, List.of(url("velora/portfolio/a")), null, null, null, null, null, null, null,
                null, null, null, List.of("velora/portfolio/someone-elses"));

        assertThatThrownBy(() -> service.createAsAdmin(null, request)).isInstanceOf(IllegalArgumentException.class);
        verify(portfolioItemRepository, never()).save(any());
    }

    @Test
    void publicIdListMustLineUpWithTheImages() {
        SavePortfolioItemRequest request = new SavePortfolioItemRequest("T", null, 8L, null, null, null,
                PortfolioStatus.ACTIVE, List.of(url("velora/portfolio/a"), url("velora/portfolio/b")), null, null,
                null, null, null, null, null, null, null, null, List.of("velora/portfolio/a"));

        assertThatThrownBy(() -> service.createAsAdmin(null, request)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void publishAndUnpublishChangeOnlyTheStatus() {
        PortfolioItem item = existing("velora/portfolio/a");
        item.setStatus(PortfolioStatus.ACTIVE);

        PortfolioItemResponse response = service.updateStatus(1L, PortfolioStatus.DRAFT);

        assertThat(response.status()).isEqualTo(PortfolioStatus.DRAFT);
        assertThat(item.getImages()).hasSize(1);
        verify(cleanupService, never()).enqueue(any());
    }
}
