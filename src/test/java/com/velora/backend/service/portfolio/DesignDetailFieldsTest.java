package com.velora.backend.service.portfolio;

import com.velora.backend.dto.portfolio.DesignHotspot;
import com.velora.backend.dto.portfolio.MaterialDetail;
import com.velora.backend.dto.portfolio.PortfolioItemResponse;
import com.velora.backend.dto.portfolio.SavePortfolioItemRequest;
import com.velora.backend.entity.portfolio.Category;
import com.velora.backend.entity.portfolio.PortfolioItem;
import com.velora.backend.entity.portfolio.PortfolioItemHotspot;
import com.velora.backend.entity.portfolio.PortfolioItemImage;
import com.velora.backend.entity.portfolio.PortfolioStatus;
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
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/** Pins on the cover and the material inspector: replace / keep / clear rules. */
@ExtendWith(MockitoExtension.class)
class DesignDetailFieldsTest {

    @Mock private PortfolioItemRepository portfolioItemRepository;
    @Mock private UserRepository userRepository;
    @Mock private CategoryRepository categoryRepository;
    @Mock private BookingRepository bookingRepository;
    @Mock private CloudinaryCleanupService cleanupService;

    private PortfolioItemService service;
    private final Category balcony = Category.builder().id(8L).name("Balcony").build();

    @BeforeEach
    void setUp() {
        service = new PortfolioItemService(org.mockito.Mockito.mock(com.velora.backend.service.media.ImageUrlPolicy.class), portfolioItemRepository, new PortfolioItemMapper(), userRepository,
                categoryRepository, bookingRepository, MediaTestSupport.resolver(), cleanupService);
        lenient().when(categoryRepository.findById(8L)).thenReturn(Optional.of(balcony));
        lenient().when(portfolioItemRepository.save(any(PortfolioItem.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private static DesignHotspot pin(String x, String y, String title) {
        return new DesignHotspot(new BigDecimal(x), new BigDecimal(y), title, "  body of " + title + "  ");
    }

    private static final MaterialDetail PLANTERS = new MaterialDetail(" Wall-Mounted Planters ", "Powder-Coated",
            "Galvanized steel troughs", " ", null);

    private SavePortfolioItemRequest request(List<String> images, List<DesignHotspot> pins, List<MaterialDetail> materials) {
        return new SavePortfolioItemRequest("T", null, 8L, null, null, null, PortfolioStatus.ACTIVE, images, null, null,
                null, null, null, null, null, null, null, null, null, pins, materials);
    }

    private PortfolioItem existingWithPins(String cover) {
        PortfolioItem item = PortfolioItem.builder().id(1L).title("T").category(balcony).coverImageUrl(cover).build();
        item.getImages().add(PortfolioItemImage.builder().portfolioItem(item).imageUrl(cover).sortOrder(0).build());
        item.getHotspots().add(PortfolioItemHotspot.builder().portfolioItem(item).x(new BigDecimal("0.5"))
                .y(new BigDecimal("0.5")).title("Old pin").sortOrder(0).build());
        when(portfolioItemRepository.findById(1L)).thenReturn(Optional.of(item));
        return item;
    }

    @Test
    void createStoresPinsAndMaterialsInOrderTrimmed() {
        PortfolioItemResponse created = service.createAsAdmin(null, request(List.of("https://img/cover.jpg"),
                List.of(pin("0.62", "0.31", "Planter Grid"), pin("0.1", "0.9", "Drip Tray")), List.of(PLANTERS)));

        assertThat(created.hotspots()).extracting(DesignHotspot::title).containsExactly("Planter Grid", "Drip Tray");
        assertThat(created.hotspots().get(0).body()).isEqualTo("body of Planter Grid");
        assertThat(created.hotspots().get(0).x()).isEqualByComparingTo("0.62");
        assertThat(created.materialDetails()).hasSize(1);
        MaterialDetail stored = created.materialDetails().get(0);
        assertThat(stored.name()).isEqualTo("Wall-Mounted Planters");
        assertThat(stored.suitability()).as("blank becomes nothing").isNull();
    }

    @Test
    void emptyFieldsAreOmittedFromTheResponse() {
        PortfolioItemResponse created = service.createAsAdmin(null, request(List.of("https://img/c.jpg"), null, null));

        assertThat(created.hotspots()).isNull();
        assertThat(created.materialDetails()).isNull();
    }

    @Test
    void pinsNeedACoverImage() {
        assertThatThrownBy(() -> service.createAsAdmin(null, request(List.of(), List.of(pin("0.5", "0.5", "x")), null)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("cover");
    }

    @Test
    void omittedPinsAreKeptWhileTheCoverStaysTheSame() {
        PortfolioItem item = existingWithPins("https://img/cover.jpg");

        service.updateAsAdmin(1L, null, request(List.of("https://img/cover.jpg", "https://img/second.jpg"), null, null));

        assertThat(item.getHotspots()).extracting(PortfolioItemHotspot::getTitle).containsExactly("Old pin");
    }

    @Test
    void replacingTheCoverDropsPinsThatWereNotResent() {
        PortfolioItem item = existingWithPins("https://img/cover.jpg");

        service.updateAsAdmin(1L, null, request(List.of("https://img/other.jpg"), null, null));

        assertThat(item.getHotspots()).isEmpty();
    }

    @Test
    void replacingTheCoverWithNewPinsStoresThem() {
        PortfolioItem item = existingWithPins("https://img/cover.jpg");

        service.updateAsAdmin(1L, null, request(List.of("https://img/other.jpg"), List.of(pin("0.2", "0.3", "New pin")), null));

        assertThat(item.getHotspots()).extracting(PortfolioItemHotspot::getTitle).containsExactly("New pin");
    }

    @Test
    void anEmptyListClearsPinsAndMaterials() {
        PortfolioItem item = existingWithPins("https://img/cover.jpg");

        service.updateAsAdmin(1L, null, request(List.of("https://img/cover.jpg"), List.of(), List.of()));

        assertThat(item.getHotspots()).isEmpty();
        assertThat(item.getMaterialDetails()).isEmpty();
    }

    @Test
    void omittedMaterialsAreKeptAndSentOnesReplaceThem() {
        PortfolioItem item = existingWithPins("https://img/cover.jpg");
        service.updateAsAdmin(1L, null, request(List.of("https://img/cover.jpg"), null, List.of(PLANTERS)));
        assertThat(item.getMaterialDetails()).hasSize(1);

        service.updateAsAdmin(1L, null, request(List.of("https://img/cover.jpg"), null, null));
        assertThat(item.getMaterialDetails()).as("kept when omitted").hasSize(1);
    }
}
