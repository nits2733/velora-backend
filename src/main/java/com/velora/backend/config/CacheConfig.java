package com.velora.backend.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.TimeUnit;

/**
 * Categories and the customer-facing design pages are read far more often than an admin changes them, so they
 * are cached and evicted whenever an admin saves (see the {@code @CacheEvict} on the category and portfolio
 * services). The time limits are only a safety net for a change made behind the application's back, such as a
 * migration.
 */
@Configuration
@EnableCaching
public class CacheConfig {

    @Bean
    public CacheManager cacheManager() {
        // Two entries: the customer view and the admin's "include hidden" view of the category list.
        CaffeineCacheManager manager = new CaffeineCacheManager("categories");
        manager.setCaffeine(Caffeine.newBuilder().expireAfterWrite(1, TimeUnit.HOURS).maximumSize(2));
        manager.registerCustomCache("portfolioSearch",
                Caffeine.newBuilder().expireAfterWrite(60, TimeUnit.SECONDS).maximumSize(200).build());
        manager.registerCustomCache("exploreDesigns",
                Caffeine.newBuilder().expireAfterWrite(10, TimeUnit.MINUTES).maximumSize(500).build());
        manager.registerCustomCache("exploreStyles",
                Caffeine.newBuilder().expireAfterWrite(10, TimeUnit.MINUTES).maximumSize(5).build());
        return manager;
    }
}
