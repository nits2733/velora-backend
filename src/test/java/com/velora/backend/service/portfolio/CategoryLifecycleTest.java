package com.velora.backend.service.portfolio;

import com.velora.backend.dto.portfolio.CategoryReassignResponse;
import com.velora.backend.dto.portfolio.CategoryResponse;
import com.velora.backend.dto.portfolio.PatchCategoryRequest;
import com.velora.backend.dto.portfolio.ReassignCategoryRequest;
import com.velora.backend.entity.portfolio.Category;
import com.velora.backend.entity.portfolio.PortfolioItem;
import com.velora.backend.entity.portfolio.ServiceGroup;
import com.velora.backend.exception.DuplicateResourceException;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.mapper.portfolio.PortfolioItemMapper;
import com.velora.backend.repository.booking.BookingRepository;
import com.velora.backend.repository.portfolio.CategoryRepository;
import com.velora.backend.repository.portfolio.PortfolioItemRepository;
import com.velora.backend.service.media.CloudinaryCleanupService;
import com.velora.backend.service.media.MediaTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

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

/** Category image lifecycle, partial update and safe reassignment. */
@ExtendWith(MockitoExtension.class)
class CategoryLifecycleTest {

    @Mock private CategoryRepository categoryRepository;
    @Mock private BookingRepository bookingRepository;
    @Mock private PortfolioItemRepository portfolioItemRepository;
    @Mock private CloudinaryCleanupService cleanupService;

    private CategoryService service;
    private Category kitchen;
    private Category bath;
    private Category plumbing;

    @BeforeEach
    void setUp() {
        service = new CategoryService(categoryRepository, bookingRepository, portfolioItemRepository,
                new PortfolioItemMapper(), MediaTestSupport.resolver(), cleanupService);
        kitchen = Category.builder().id(1L).name("Kitchen").serviceGroup(ServiceGroup.HOME_PROJECT)
                .description("old").icon("home").imageUrl(url("velora/categories/old")).imagePublicId("velora/categories/old").build();
        bath = Category.builder().id(2L).name("Bath").serviceGroup(ServiceGroup.HOME_PROJECT).build();
        plumbing = Category.builder().id(3L).name("Plumbing").serviceGroup(ServiceGroup.INDIVIDUAL_SERVICE).build();
        lenient().when(categoryRepository.findById(1L)).thenReturn(Optional.of(kitchen));
        lenient().when(categoryRepository.findById(2L)).thenReturn(Optional.of(bath));
        lenient().when(categoryRepository.findById(3L)).thenReturn(Optional.of(plumbing));
        lenient().when(categoryRepository.save(any(Category.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    // --- image lifecycle ----------------------------------------------------------------------------

    @Test
    void replacingTheImageStoresTheNewPublicIdAndReleasesTheOldOne() {
        CategoryResponse response = service.updateImage(1L, url("velora/categories/new"), null);

        assertThat(response.imagePublicId()).isEqualTo("velora/categories/new");
        assertThat(kitchen.getImagePublicId()).isEqualTo("velora/categories/new");
        verify(cleanupService).enqueue(List.of("velora/categories/old"));
    }

    @Test
    void settingTheSameImageAgainReleasesNothing() {
        service.updateImage(1L, url("velora/categories/old"), "velora/categories/old");

        verify(cleanupService, never()).enqueue(any());
    }

    @Test
    void replacingALegacyImageReleasesNothing() {
        bath.setImageUrl("https://legacy.example/bath.jpg");

        service.updateImage(2L, url("velora/categories/bath"), null);

        verify(cleanupService, never()).enqueue(any());
        assertThat(bath.getImagePublicId()).isEqualTo("velora/categories/bath");
    }

    @Test
    void deletingACategoryReleasesItsImageAfterTheDelete() {
        service.deleteCategory(1L);

        var order = org.mockito.Mockito.inOrder(categoryRepository, cleanupService);
        order.verify(categoryRepository).delete(kitchen);
        order.verify(cleanupService).enqueue(List.of("velora/categories/old"));
    }

    @Test
    void aBlockedDeleteReleasesNothing() {
        when(bookingRepository.existsByCategoryId(1L)).thenReturn(true);

        assertThatThrownBy(() -> service.deleteCategory(1L)).isInstanceOf(InvalidStateTransitionException.class);

        verify(cleanupService, never()).enqueue(any());
    }

    // --- partial update --------------------------------------------------------------------------------

    @Test
    void patchLeavesOmittedFieldsUntouched() {
        PatchCategoryRequest patch = new PatchCategoryRequest("Kitchens", null, null, null, null, null, null, null,
                null, null, null, null);

        CategoryResponse response = service.patchCategory(1L, patch);

        assertThat(response.name()).isEqualTo("Kitchens");
        assertThat(kitchen.getDescription()).isEqualTo("old");
        assertThat(kitchen.getIcon()).isEqualTo("home");
        assertThat(kitchen.getImagePublicId()).isEqualTo("velora/categories/old");
        assertThat(kitchen.isActive()).isTrue();
        verify(cleanupService, never()).enqueue(any());
    }

    @Test
    void patchWithEmptyStringClearsAndOtherwiseSets() {
        PatchCategoryRequest patch = new PatchCategoryRequest(null, "", null, "", null, false, 5, "", "pitch", null,
                null, List.of("Sinks"));

        service.patchCategory(1L, patch);

        assertThat(kitchen.getDescription()).isNull();
        assertThat(kitchen.getIcon()).isNull();
        assertThat(kitchen.getImageUrl()).isNull();
        assertThat(kitchen.getImagePublicId()).isNull();
        assertThat(kitchen.isActive()).isFalse();
        assertThat(kitchen.getDisplayOrder()).isEqualTo(5);
        assertThat(kitchen.getBlurb()).isEqualTo("pitch");
        assertThat(kitchen.getTypicalJobs()).containsExactly("Sinks");
        verify(cleanupService).enqueue(List.of("velora/categories/old"));
    }

    @Test
    void patchRejectsADuplicateName() {
        when(categoryRepository.existsByParentIsNullAndNameIgnoreCaseAndIdNot("Bath", 1L)).thenReturn(true);

        assertThatThrownBy(() -> service.patchCategory(1L, new PatchCategoryRequest("Bath", null, null, null, null,
                null, null, null, null, null, null, null))).isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void patchServiceGroupCascadesToSubcategories() {
        Category child = Category.builder().id(9L).name("Modular").serviceGroup(ServiceGroup.HOME_PROJECT).parent(kitchen).build();
        kitchen.setSubcategories(List.of(child));

        service.patchCategory(1L, new PatchCategoryRequest(null, null, ServiceGroup.INDIVIDUAL_SERVICE, null, null,
                null, null, null, null, null, null, null));

        assertThat(child.getServiceGroup()).isEqualTo(ServiceGroup.INDIVIDUAL_SERVICE);
    }

    // --- reassignment ----------------------------------------------------------------------------------

    private PortfolioItem itemIn(Category category, long id) {
        return PortfolioItem.builder().id(id).title("t" + id).category(category).build();
    }

    @Test
    void reassignMovesEveryItemToTheTarget() {
        List<PortfolioItem> items = List.of(itemIn(kitchen, 10), itemIn(kitchen, 11));
        when(portfolioItemRepository.findByCategoryId(1L)).thenReturn(items);

        CategoryReassignResponse response = service.reassignPortfolio(1L, new ReassignCategoryRequest(2L, null));

        assertThat(items).allMatch(item -> item.getCategory() == bath);
        assertThat(response).isEqualTo(new CategoryReassignResponse(1L, 2L, 2, false));
        verify(categoryRepository, never()).delete(any(Category.class));
    }

    @Test
    void reassignAndDeleteRemovesTheEmptiedSourceAndItsImage() {
        when(portfolioItemRepository.findByCategoryId(1L)).thenReturn(List.of(itemIn(kitchen, 10)));

        CategoryReassignResponse response = service.reassignPortfolio(1L, new ReassignCategoryRequest(2L, true));

        assertThat(response.sourceDeleted()).isTrue();
        verify(categoryRepository).delete(kitchen);
        verify(cleanupService).enqueue(List.of("velora/categories/old"));
    }

    @Test
    void reassignToTheSameCategoryIsRejected() {
        assertThatThrownBy(() -> service.reassignPortfolio(1L, new ReassignCategoryRequest(1L, true)))
                .isInstanceOf(IllegalArgumentException.class);
        verify(portfolioItemRepository, never()).saveAll(any());
    }

    @Test
    void reassignRequiresBothCategoriesToExist() {
        assertThatThrownBy(() -> service.reassignPortfolio(1L, new ReassignCategoryRequest(99L, null)))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.reassignPortfolio(98L, new ReassignCategoryRequest(2L, null)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void reassignAcrossServiceGroupsIsRejected() {
        assertThatThrownBy(() -> service.reassignPortfolio(1L, new ReassignCategoryRequest(3L, null)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("service groups");
        verify(portfolioItemRepository, never()).saveAll(any());
    }

    @Test
    void reassignIntoAHiddenCategoryIsRefused() {
        bath.setActive(false);

        assertThatThrownBy(() -> service.reassignPortfolio(1L, new ReassignCategoryRequest(2L, null)))
                .isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void reassignAndDeleteIsRefusedBeforeMovingAnythingWhenBookingsUseTheSource() {
        when(bookingRepository.existsByCategoryId(1L)).thenReturn(true);

        assertThatThrownBy(() -> service.reassignPortfolio(1L, new ReassignCategoryRequest(2L, true)))
                .isInstanceOf(InvalidStateTransitionException.class);

        verify(portfolioItemRepository, never()).saveAll(any());
        verify(categoryRepository, never()).delete(any(Category.class));
        verify(cleanupService, never()).enqueue(any());
    }

    @Test
    void reassignAndDeleteIsRefusedWhenTheSourceHasSubcategories() {
        when(categoryRepository.existsByParentId(1L)).thenReturn(true);

        assertThatThrownBy(() -> service.reassignPortfolio(1L, new ReassignCategoryRequest(2L, true)))
                .isInstanceOf(InvalidStateTransitionException.class);
        verify(portfolioItemRepository, never()).saveAll(any());
    }

    @Test
    void reassignWithoutDeletingStillWorksWhenBookingsUseTheSource() {
        lenient().when(bookingRepository.existsByCategoryId(1L)).thenReturn(true);
        when(portfolioItemRepository.findByCategoryId(1L)).thenReturn(List.of(itemIn(kitchen, 10)));

        assertThat(service.reassignPortfolio(1L, new ReassignCategoryRequest(2L, false)).movedPortfolioItems()).isEqualTo(1);
    }
}
