package com.laioffer.onlineorder.entity;


import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import java.math.BigDecimal;


/** A dish in a placed order. Name and price are snapshots, so later menu edits do not rewrite history. */
@Table("order_lines")
public record OrderLineEntity(
        @Id Long id,
        Long orderId,
        Long menuItemId,
        Long restaurantId,
        String menuItemName,
        BigDecimal price,
        Integer quantity
) {
}
