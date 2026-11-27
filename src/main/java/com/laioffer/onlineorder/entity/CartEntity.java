package com.laioffer.onlineorder.entity;


import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import java.math.BigDecimal;


@Table("carts")
public record CartEntity(
        @Id Long id,
        Long customerId,
        BigDecimal totalPrice
) {
}
