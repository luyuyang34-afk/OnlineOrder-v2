package com.laioffer.onlineorder.service;


import com.laioffer.onlineorder.config.CacheConfig;
import com.laioffer.onlineorder.entity.MenuItemEntity;
import com.laioffer.onlineorder.entity.RestaurantEntity;
import com.laioffer.onlineorder.model.MenuItemDto;
import com.laioffer.onlineorder.model.RestaurantDto;
import com.laioffer.onlineorder.repository.MenuItemRepository;
import com.laioffer.onlineorder.repository.RestaurantRepository;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;


@Service
public class RestaurantService {


    private final MenuItemRepository menuItemRepository;
    private final RestaurantRepository restaurantRepository;


    public RestaurantService(
            RestaurantRepository restaurantRepository,
            MenuItemRepository menuItemRepository) {
        this.restaurantRepository = restaurantRepository;
        this.menuItemRepository = menuItemRepository;
    }


    /** Two queries in total (restaurants + all menu items), grouped in memory: no N+1. */
    @Cacheable(CacheConfig.RESTAURANTS)
    public List<RestaurantDto> getRestaurants() {
        List<RestaurantEntity> restaurantEntities = new ArrayList<>(restaurantRepository.findAll());
        restaurantEntities.sort(Comparator.comparing(RestaurantEntity::id));
        List<MenuItemEntity> menuItemEntities = menuItemRepository.findAll();
        Map<Long, List<MenuItemDto>> groupedMenuItems = new HashMap<>();
        for (MenuItemEntity menuItemEntity : menuItemEntities) {
            List<MenuItemDto> group = groupedMenuItems.computeIfAbsent(menuItemEntity.restaurantId(), k -> new ArrayList<>());
            MenuItemDto menuItemDto = new MenuItemDto(menuItemEntity);
            group.add(menuItemDto);
        }
        List<RestaurantDto> results = new ArrayList<>();
        for (RestaurantEntity restaurantEntity : restaurantEntities) {
            List<MenuItemDto> menuItems = groupedMenuItems.getOrDefault(restaurantEntity.id(), new ArrayList<>());
            menuItems.sort(Comparator.comparing(MenuItemDto::id));
            results.add(new RestaurantDto(restaurantEntity, menuItems));
        }
        return results;
    }
}
