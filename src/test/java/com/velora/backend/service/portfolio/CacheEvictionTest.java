package com.velora.backend.service.portfolio;

import com.velora.backend.config.CacheConfig;
import com.velora.backend.dto.portfolio.PatchCategoryRequest;
import com.velora.backend.entity.portfolio.Category;
import com.velora.backend.entity.portfolio.ServiceGroup;
import com.velora.backend.mapper.portfolio.PortfolioItemMapper;
import com.velora.backend.repository.booking.BookingRepository;
import com.velora.backend.repository.portfolio.CategoryRepository;
import com.velora.backend.repository.portfolio.PortfolioItemRepository;
import com.velora.backend.service.media.CloudinaryCleanupService;
import com.velora.backend.service.media.MediaTestSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Runs the real cache and transaction proxies (with the real {@link CacheConfig}) around {@link CategoryService}:
 * reads are cached, and every administrative write empties the caches again.
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = CacheEvictionTest.Config.class)
class CacheEvictionTest {

    @Configuration
    @EnableTransactionManagement
    @Import(CacheConfig.class)
    static class Config {
        @Bean CategoryRepository categoryRepository() { return mock(CategoryRepository.class); }
        @Bean BookingRepository bookingRepository() { return mock(BookingRepository.class); }
        @Bean PortfolioItemRepository portfolioItemRepository() { return mock(PortfolioItemRepository.class); }
        @Bean CloudinaryCleanupService cleanupService() { return mock(CloudinaryCleanupService.class); }

        @Bean PlatformTransactionManager transactionManager() {
            return new AbstractPlatformTransactionManager() {
                @Override protected Object doGetTransaction() { return new Object(); }
                @Override protected void doBegin(Object t, org.springframework.transaction.TransactionDefinition d) { }
                @Override protected void doCommit(DefaultTransactionStatus s) { }
                @Override protected void doRollback(DefaultTransactionStatus s) { }
            };
        }

        @Bean CategoryService categoryService(CategoryRepository c, BookingRepository b, PortfolioItemRepository p,
                                              CloudinaryCleanupService cleanup) {
            return new CategoryService(c, b, p, new PortfolioItemMapper(), MediaTestSupport.resolver(), cleanup);
        }
    }

    @Autowired private CategoryService service;
    @Autowired private CategoryRepository categoryRepository;

    @Test
    void categoryListIsCachedUntilAnAdminWriteEvictsIt() {
        Category kitchen = Category.builder().id(1L).name("Kitchen").serviceGroup(ServiceGroup.HOME_PROJECT).build();
        reset(categoryRepository);
        when(categoryRepository.findByParentIsNull()).thenReturn(List.of(kitchen));
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(kitchen));
        when(categoryRepository.save(any(Category.class))).thenAnswer(inv -> inv.getArgument(0));

        service.getAllCategories(false);
        service.getAllCategories(false);
        verify(categoryRepository, times(1)).findByParentIsNull();          // second read came from the cache

        service.getAllCategories(true);                                      // the admin view is cached separately
        verify(categoryRepository, times(2)).findByParentIsNull();

        service.patchCategory(1L, new PatchCategoryRequest(null, null, null, null, null, false, null, null, null, null, null, null));

        service.getAllCategories(false);                                     // evicted: reads the database again
        verify(categoryRepository, times(3)).findByParentIsNull();
    }
}
