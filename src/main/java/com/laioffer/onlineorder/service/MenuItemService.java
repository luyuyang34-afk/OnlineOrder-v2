package com.laioffer.onlineorder.service;


import com.laioffer.onlineorder.config.CacheConfig;
import com.laioffer.onlineorder.entity.MenuItemEntity;
import com.laioffer.onlineorder.exception.NotFoundException;
import com.laioffer.onlineorder.model.UpdateMenuItemBody;
import com.laioffer.onlineorder.repository.MenuItemRepository;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;


@Service
public class MenuItemService {


    private final MenuItemRepository menuItemRepository;
    private final MenuCacheInvalidator menuCacheInvalidator;


    public MenuItemService(MenuItemRepository menuItemRepository, MenuCacheInvalidator menuCacheInvalidator) {
        this.menuItemRepository = menuItemRepository;
        this.menuCacheInvalidator = menuCacheInvalidator;
    }


    @Cacheable(cacheNames = CacheConfig.MENU, key = "#restaurantId")
    public List<MenuItemEntity> getMenuItemsByRestaurantId(long restaurantId) {
        return menuItemRepository.getByRestaurantId(restaurantId);
    }


    public MenuItemEntity getMenuItemById(long id) {
        return menuItemRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Menu item " + id + " does not exist."));
    }


    /** Admin price / stock change, followed by an explicit eviction of that restaurant's cached menu. */
    @Transactional
    public MenuItemEntity updateMenuItem(long id, UpdateMenuItemBody body) {
        MenuItemEntity existing = getMenuItemById(id);
        if (body.price() != null) {
            menuItemRepository.updatePrice(id, body.price());
        }
        if (body.stock() != null) {
            menuItemRepository.updateStock(id, body.stock());
        }
        menuCacheInvalidator.evictRestaurants(List.of(existing.restaurantId()));
        return getMenuItemById(id);
    }
}
