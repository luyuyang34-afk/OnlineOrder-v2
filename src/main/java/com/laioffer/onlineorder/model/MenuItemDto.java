package com.laioffer.onlineorder.model;


import com.laioffer.onlineorder.entity.MenuItemEntity;

import java.math.BigDecimal;


public record MenuItemDto(
        Long id,
        String name,
        String description,
        BigDecimal price,
        String imageUrl,
        Integer stock
) {


    public MenuItemDto(MenuItemEntity entity) {
        this(entity.id(), entity.name(), entity.description(), entity.price(), entity.imageUrl(), entity.stock());
    }
}
