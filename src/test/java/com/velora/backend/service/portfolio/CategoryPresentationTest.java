package com.velora.backend.service.portfolio;

import com.velora.backend.dto.portfolio.CategoryResponse;
import com.velora.backend.dto.portfolio.CreateCategoryRequest;
import com.velora.backend.dto.portfolio.UpdateCategoryRequest;
import com.velora.backend.entity.portfolio.Category;
import com.velora.backend.entity.portfolio.ServiceGroup;
import com.velora.backend.mapper.portfolio.PortfolioItemMapper;
import com.velora.backend.repository.booking.BookingRepository;
import com.velora.backend.repository.portfolio.CategoryRepository;
import com.velora.backend.repository.portfolio.PortfolioItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** How the customer app is told to present each service, and which ones it is allowed to see. */
@ExtendWith(MockitoExtension.class)
class CategoryPresentationTest {

    @Mock private CategoryRepository categoryRepository;
    @Mock private BookingRepository bookingRepository;
    @Mock private PortfolioItemRepository portfolioItemRepository;

    private CategoryService service;

    @BeforeEach
    void setUp() {
        service = new CategoryService(categoryRepository, bookingRepository, portfolioItemRepository, new PortfolioItemMapper(), com.velora.backend.service.media.MediaTestSupport.resolver(), org.mockito.Mockito.mock(com.velora.backend.service.media.CloudinaryCleanupService.class));
        lenient().when(categoryRepository.save(any(Category.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private static Category category(long id, String name, Integer order, boolean active) {
        return Category.builder().id(id).name(name).serviceGroup(ServiceGroup.INDIVIDUAL_SERVICE)
                .displayOrder(order).active(active).build();
    }

    // --- what customers see ---------------------------------------------------------------------------

    @Test
    void customersGetOnlySwitchedOnCategoriesInDisplayOrderThenByName() {
        Category zeta = category(1, "Zeta", null, true);
        Category alpha = category(2, "Alpha", null, true);
        Category first = category(3, "Late Name", 1, true);
        Category hidden = category(4, "Hidden", 0, false);
        when(categoryRepository.findByParentIsNull()).thenReturn(List.of(zeta, alpha, first, hidden));

        List<CategoryResponse> result = service.getAllCategories(false);

        assertThat(result).extracting(CategoryResponse::name).containsExactly("Late Name", "Alpha", "Zeta");
    }

    @Test
    void anAdminCanAskForHiddenOnesToo() {
        when(categoryRepository.findByParentIsNull()).thenReturn(List.of(
                category(1, "Visible", 2, true), category(2, "Hidden", 1, false)));

        List<CategoryResponse> result = service.getAllCategories(true);

        assertThat(result).extracting(CategoryResponse::name).containsExactly("Hidden", "Visible");
        assertThat(result.get(0).active()).isFalse();
    }

    @Test
    void hiddenSubcategoriesAreLeftOutForCustomersAndChildrenFollowTheDisplayOrder() {
        Category parent = category(1, "Painting", 1, true);
        Category beta = category(11, "Beta", 2, true);
        Category alpha = category(12, "Alpha", 1, true);
        Category off = category(13, "Off", null, false);
        parent.setSubcategories(new ArrayList<>(List.of(beta, off, alpha)));
        when(categoryRepository.findByParentIsNull()).thenReturn(List.of(parent));

        CategoryResponse forCustomers = service.getAllCategories(false).get(0);
        CategoryResponse forAdmin = service.getAllCategories(true).get(0);

        assertThat(forCustomers.subcategories()).extracting(CategoryResponse::name).containsExactly("Alpha", "Beta");
        assertThat(forAdmin.subcategories()).extracting(CategoryResponse::name).containsExactly("Alpha", "Beta", "Off");
    }

    @Test
    void theResponseCarriesThePresentationFields() {
        Category painting = category(1, "Painting", 3, true);
        painting.setIcon("edit-3");
        painting.setBlurb("Fresh walls.");
        painting.setScope("Walls and finishes.");
        painting.setBrowseGroup("Painting & Finishes");
        painting.setTypicalJobs(new ArrayList<>(List.of("Interior walls", "Texture finishes")));
        when(categoryRepository.findByParentIsNull()).thenReturn(List.of(painting));

        CategoryResponse response = service.getAllCategories(false).get(0);

        assertThat(response.icon()).isEqualTo("edit-3");
        assertThat(response.blurb()).isEqualTo("Fresh walls.");
        assertThat(response.scope()).isEqualTo("Walls and finishes.");
        assertThat(response.browseGroup()).isEqualTo("Painting & Finishes");
        assertThat(response.typicalJobs()).containsExactly("Interior walls", "Texture finishes");
        assertThat(response.displayOrder()).isEqualTo(3);
        assertThat(response.active()).isTrue();
    }

    // --- what the admin sets ------------------------------------------------------------------------------

    @Test
    void creatingStoresThePresentationAndDefaultsToSwitchedOn() {
        when(categoryRepository.existsByParentIsNullAndNameIgnoreCase("Plumbing")).thenReturn(false);

        service.createCategory(new CreateCategoryRequest("Plumbing", "d", ServiceGroup.INDIVIDUAL_SERVICE, null, null,
                null, 4, " droplet ", " Leak-free fittings. ", " Repairs. ", " Essential Works ",
                List.of(" Leak repairs ", "", "Leak repairs", "Taps")));

        ArgumentCaptor<Category> saved = ArgumentCaptor.forClass(Category.class);
        verify(categoryRepository).save(saved.capture());
        Category category = saved.getValue();
        assertThat(category.isActive()).isTrue();
        assertThat(category.getDisplayOrder()).isEqualTo(4);
        assertThat(category.getIcon()).isEqualTo("droplet");
        assertThat(category.getBlurb()).isEqualTo("Leak-free fittings.");
        assertThat(category.getScope()).isEqualTo("Repairs.");
        assertThat(category.getBrowseGroup()).isEqualTo("Essential Works");
        assertThat(category.getTypicalJobs()).as("trimmed, blanks and repeats dropped").containsExactly("Leak repairs", "Taps");
    }

    @Test
    void anOldStyleRequestStillWorks() {
        when(categoryRepository.existsByParentIsNullAndNameIgnoreCase("Plumbing")).thenReturn(false);

        service.createCategory(new CreateCategoryRequest("Plumbing", "d", ServiceGroup.INDIVIDUAL_SERVICE, null, null));

        ArgumentCaptor<Category> saved = ArgumentCaptor.forClass(Category.class);
        verify(categoryRepository).save(saved.capture());
        assertThat(saved.getValue().isActive()).isTrue();
        assertThat(saved.getValue().getIcon()).isNull();
        assertThat(saved.getValue().getTypicalJobs()).isEmpty();
    }

    @Test
    void updatingReplacesThePresentationButKeepsActiveAndImageWhenOmitted() {
        Category existing = category(5, "Plumbing", 9, false);
        existing.setImageUrl("https://img/old.jpg");
        existing.setIcon("old-icon");
        existing.setBlurb("Old blurb");
        existing.getTypicalJobs().add("Old job");
        when(categoryRepository.findById(5L)).thenReturn(Optional.of(existing));
        when(categoryRepository.existsByParentIsNullAndNameIgnoreCaseAndIdNot("Plumbing", 5L)).thenReturn(false);

        service.updateCategory(5L, new UpdateCategoryRequest("Plumbing", "d", ServiceGroup.INDIVIDUAL_SERVICE, null, null,
                null, null, "droplet", null, null, null, List.of("Taps")));

        assertThat(existing.isActive()).as("omitted active is kept").isFalse();
        assertThat(existing.getImageUrl()).as("omitted image is kept").isEqualTo("https://img/old.jpg");
        assertThat(existing.getIcon()).isEqualTo("droplet");
        assertThat(existing.getBlurb()).as("omitted presentation fields are cleared").isNull();
        assertThat(existing.getDisplayOrder()).isNull();
        assertThat(existing.getTypicalJobs()).containsExactly("Taps");
    }

    @Test
    void anAdminCanHideAndReShowACategory() {
        Category existing = category(5, "Plumbing", null, true);
        when(categoryRepository.findById(5L)).thenReturn(Optional.of(existing));
        when(categoryRepository.existsByParentIsNullAndNameIgnoreCaseAndIdNot("Plumbing", 5L)).thenReturn(false);

        service.updateCategory(5L, new UpdateCategoryRequest("Plumbing", null, ServiceGroup.INDIVIDUAL_SERVICE, null, null,
                false, null, null, null, null, null, null));
        assertThat(existing.isActive()).isFalse();

        service.updateCategory(5L, new UpdateCategoryRequest("Plumbing", null, ServiceGroup.INDIVIDUAL_SERVICE, null, null,
                true, null, null, null, null, null, null));
        assertThat(existing.isActive()).isTrue();
    }
}
