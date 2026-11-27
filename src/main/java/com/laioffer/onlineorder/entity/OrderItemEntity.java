package com.laioffer.onlineorder.entity;


import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import java.math.BigDecimal;


/**
 * One line of a customer's cart (the table keeps its course name, "order_items").
 * {@code price} is the menu price captured when the dish was added.
 */
@Table("order_items")
public record OrderItemEntity(
        @Id Long id,
        Long menuItemId,
        Long cartId,
        BigDecimal price,
        Integer quantity
) {
}
