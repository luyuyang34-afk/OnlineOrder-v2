package com.laioffer.onlineorder.config;


import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.cache.support.NoOpCacheManager;
import org.springframework.cache.transaction.TransactionAwareCacheManagerProxy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;


/**
 * Caffeine caches with a TTL per data type:
 * <ul>
 *   <li>{@code restaurants} / {@code menu}: read-heavy, change rarely, 10 min. Evicted explicitly after a
 *       price or stock change (admin update, checkout), so the TTL is only a safety net.</li>
 *   <li>{@code cart}: per customer, changes often, 30 s. Evicted on every cart write.</li>
 * </ul>
 * The manager is wrapped in {@link TransactionAwareCacheManagerProxy}: an eviction inside a transaction runs
 * after commit, so a concurrent reader cannot put the old (uncommitted-away) data back into the cache.
 */
@Configuration
public class CacheConfig {


    public static final String RESTAURANTS = "restaurants";
    public static final String MENU = "menu";
    public static final String CART = "cart";


    /** CACHE_ENABLED=false turns caching off (every read hits PostgreSQL); used for load-test comparisons. */
    @Bean
    public CacheManager cacheManager(@Value("${quickbite.cache.enabled:true}") boolean enabled) {
        if (!enabled) {
            return new NoOpCacheManager();
        }
        CaffeineCacheManager caffeine = new CaffeineCacheManager();
        caffeine.registerCustomCache(RESTAURANTS, Caffeine.newBuilder()
                .expireAfterWrite(Duration.ofMinutes(10))
                .maximumSize(10)
                .recordStats()
                .build());
        caffeine.registerCustomCache(MENU, Caffeine.newBuilder()
                .expireAfterWrite(Duration.ofMinutes(10))
                .maximumSize(1_000)
                .recordStats()
                .build());
        caffeine.registerCustomCache(CART, Caffeine.newBuilder()
                .expireAfterWrite(Duration.ofSeconds(30))
                .maximumSize(10_000)
                .recordStats()
                .build());
        return new TransactionAwareCacheManagerProxy(caffeine);
    }
}
