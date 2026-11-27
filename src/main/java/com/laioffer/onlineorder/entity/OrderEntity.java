package com.laioffer.onlineorder.entity;


import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import java.math.BigDecimal;
import java.time.OffsetDateTime;


/** A placed order. Rows are created by {@code OrderRepository.tryCreate} so the idempotency key is enforced in SQL. */
@Table("orders")
public record OrderEntity(
        @Id Long id,
        Long customerId,
        String idempotencyKey,
        BigDecimal totalPrice,
        String status,
        OffsetDateTime createdAt
) {
}
