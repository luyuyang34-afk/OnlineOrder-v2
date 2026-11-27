package com.laioffer.onlineorder.service;


import com.laioffer.onlineorder.config.CacheConfig;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;

import java.util.Collection;


/** Targeted eviction of menu data after a price or stock change. Inside a transaction it runs after commit. */
@Component
public class MenuCacheInvalidator {


    private final CacheManager cacheManager;


    public MenuCacheInvalidator(CacheManager cacheManager) {
        this.cacheManager = cacheManager;
    }


    public void evictRestaurants(Collection<Long> restaurantIds) {
        Cache menu = cacheManager.getCache(CacheConfig.MENU);
        if (menu != null) {
            restaurantIds.forEach(menu::evict);
        }
        // The all-restaurants response embeds every menu, so it is stale as well.
        Cache restaurants = cacheManager.getCache(CacheConfig.RESTAURANTS);
        if (restaurants != null) {
            restaurants.clear();
        }
    }
}
