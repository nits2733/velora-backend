package com.velora.backend.service.portfolio;

import com.velora.backend.dto.portfolio.SavePortfolioItemRequest;
import com.velora.backend.entity.portfolio.Category;
import com.velora.backend.entity.portfolio.PortfolioItem;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.dto.portfolio.PortfolioItemResponse;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.exception.UnauthorizedActionException;
import com.velora.backend.mapper.portfolio.PortfolioItemMapper;
import com.velora.backend.repository.booking.BookingRepository;
import com.velora.backend.repository.portfolio.CategoryRepository;
import com.velora.backend.repository.portfolio.PortfolioItemRepository;
import com.velora.backend.repository.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** An admin can manage any professional's portfolio; the ownership rule is for professionals only. */
@ExtendWith(MockitoExtension.class)
class PortfolioItemServiceAdminTest {

    @Mock private PortfolioItemRepository portfolioItemRepository;
    @Mock private UserRepository userRepository;
    @Mock private CategoryRepository categoryRepository;
    @Mock private BookingRepository bookingRepository;

    private PortfolioItemService service;
    private final User owner = User.builder().id(3L).fullName("Owner Pro").role(Role.PROFESSIONAL).build();
    private final Category category = Category.builder().id(8L).name("Painting").build();
    private final SavePortfolioItemRequest request =
            new SavePortfolioItemRequest("Living room", "desc", 8L, null, "Modern", new BigDecimal("1000"));

    @BeforeEach
    void setUp() {
        service = new PortfolioItemService(org.mockito.Mockito.mock(com.velora.backend.service.media.ImageUrlPolicy.class), portfolioItemRepository, new PortfolioItemMapper(),
                userRepository, categoryRepository, bookingRepository, com.velora.backend.service.media.MediaTestSupport.resolver(), org.mockito.Mockito.mock(com.velora.backend.service.media.CloudinaryCleanupService.class));
    }

    @Test
    void createAsAdmin_addsTheItemToTheNamedProfessional() {
        when(userRepository.findById(3L)).thenReturn(Optional.of(owner));
        when(categoryRepository.findById(8L)).thenReturn(Optional.of(category));
        when(portfolioItemRepository.save(any(PortfolioItem.class))).thenAnswer(inv -> inv.getArgument(0));

        service.createAsAdmin(3L, request);

        ArgumentCaptor<PortfolioItem> saved = ArgumentCaptor.forClass(PortfolioItem.class);
        verify(portfolioItemRepository).save(saved.capture());
        assertThat(saved.getValue().getProfessional()).isSameAs(owner);
    }

    @Test
    void createAsAdmin_theProfessionalIsOptionalSoAnItemCanHaveNoOwner() {
        when(categoryRepository.findById(8L)).thenReturn(Optional.of(category));
        when(portfolioItemRepository.save(any(PortfolioItem.class))).thenAnswer(inv -> inv.getArgument(0));

        PortfolioItemResponse response = service.createAsAdmin(null, request);

        ArgumentCaptor<PortfolioItem> saved = ArgumentCaptor.forClass(PortfolioItem.class);
        verify(portfolioItemRepository).save(saved.capture());
        assertThat(saved.getValue().getProfessional()).isNull();
        assertThat(response.professionalId()).isNull();
        assertThat(response.professionalName()).isNull();
        verify(userRepository, never()).findById(any());
    }

    @Test
    void updateAsAdmin_canAddChangeAndRemoveTheProfessional() {
        PortfolioItem item = PortfolioItem.builder().id(20L).title("Old").category(category).build();
        when(portfolioItemRepository.findById(20L)).thenReturn(Optional.of(item));
        when(categoryRepository.findById(8L)).thenReturn(Optional.of(category));
        when(userRepository.findById(3L)).thenReturn(Optional.of(owner));
        when(portfolioItemRepository.save(item)).thenReturn(item);

        service.updateAsAdmin(20L, 3L, request);
        assertThat(item.getProfessional()).as("added").isSameAs(owner);

        service.updateAsAdmin(20L, null, request);
        assertThat(item.getProfessional()).as("removed: a replacement without a professional").isNull();
    }

    @Test
    void updateAsAdmin_aNamedOwnerMustBeARealProfessional() {
        PortfolioItem item = PortfolioItem.builder().id(20L).title("Old").category(category).build();
        when(portfolioItemRepository.findById(20L)).thenReturn(Optional.of(item));
        when(userRepository.findById(5L)).thenReturn(Optional.of(
                User.builder().id(5L).fullName("Customer").role(Role.CUSTOMER).build()));
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateAsAdmin(20L, 5L, request))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("not a professional");
        assertThatThrownBy(() -> service.updateAsAdmin(20L, 99L, request))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void aProfessionalCannotEditOrDeleteAnItemThatHasNoOwner() {
        PortfolioItem unowned = PortfolioItem.builder().id(30L).title("Unowned").category(category).build();
        when(portfolioItemRepository.findById(30L)).thenReturn(Optional.of(unowned));

        assertThatThrownBy(() -> service.update(3L, 30L, request)).isInstanceOf(UnauthorizedActionException.class);
        assertThatThrownBy(() -> service.delete(3L, 30L)).isInstanceOf(UnauthorizedActionException.class);

        verify(portfolioItemRepository, never()).save(any());
        verify(portfolioItemRepository, never()).delete(any(PortfolioItem.class));
    }

    @Test
    void createAsAdmin_refusesAnOwnerWhoIsNotAProfessional() {
        when(userRepository.findById(5L)).thenReturn(Optional.of(
                User.builder().id(5L).fullName("Customer").role(Role.CUSTOMER).build()));

        assertThatThrownBy(() -> service.createAsAdmin(5L, request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not a professional");
    }

    @Test
    void createAsAdmin_unknownProfessionalIsNotFound() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.createAsAdmin(99L, request))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void updateAsAdmin_editsSomeoneElsesItemWithoutAnOwnershipCheck() {
        PortfolioItem item = PortfolioItem.builder().id(20L).professional(owner).title("Old").category(category).build();
        when(portfolioItemRepository.findById(20L)).thenReturn(Optional.of(item));
        when(categoryRepository.findById(8L)).thenReturn(Optional.of(category));
        when(userRepository.findById(3L)).thenReturn(Optional.of(owner));
        when(portfolioItemRepository.save(item)).thenReturn(item);

        service.updateAsAdmin(20L, 3L, request);

        assertThat(item.getTitle()).isEqualTo("Living room");
        assertThat(item.getProfessional()).isSameAs(owner);
    }

    @Test
    void deleteAsAdmin_removesAnyItemThatNoBookingReferences() {
        PortfolioItem item = PortfolioItem.builder().id(20L).professional(owner).category(category).build();
        when(portfolioItemRepository.findById(20L)).thenReturn(Optional.of(item));
        when(bookingRepository.existsByPortfolioItemId(20L)).thenReturn(false);

        service.deleteAsAdmin(20L);

        verify(portfolioItemRepository).delete(item);
    }

    @Test
    void deleteAsAdmin_isStillBlockedWhileABookingReferencesTheItem() {
        PortfolioItem item = PortfolioItem.builder().id(20L).professional(owner).category(category).build();
        when(portfolioItemRepository.findById(20L)).thenReturn(Optional.of(item));
        when(bookingRepository.existsByPortfolioItemId(20L)).thenReturn(true);

        assertThatThrownBy(() -> service.deleteAsAdmin(20L))
                .isInstanceOf(InvalidStateTransitionException.class);

        verify(portfolioItemRepository, never()).delete(any(PortfolioItem.class));
    }
}
