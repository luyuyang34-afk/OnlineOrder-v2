package com.laioffer.onlineorder.model;


import com.laioffer.onlineorder.entity.OrderLineEntity;

import java.math.BigDecimal;


public record OrderLineDto(
        Long menuItemId,
        Long restaurantId,
        String menuItemName,
        BigDecimal price,
        Integer quantity
) {
    public OrderLineDto(OrderLineEntity entity) {
        this(entity.menuItemId(), entity.restaurantId(), entity.menuItemName(), entity.price(), entity.quantity());
    }
}
