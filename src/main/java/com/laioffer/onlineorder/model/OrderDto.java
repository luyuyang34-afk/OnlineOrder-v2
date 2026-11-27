package com.laioffer.onlineorder.model;


import com.laioffer.onlineorder.entity.OrderEntity;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;


public record OrderDto(
        Long id,
        BigDecimal totalPrice,
        String status,
        OffsetDateTime createdAt,
        List<OrderLineDto> lines
) {
    public OrderDto(OrderEntity entity, List<OrderLineDto> lines) {
        this(entity.id(), entity.totalPrice(), entity.status(), entity.createdAt(), lines);
    }
}
