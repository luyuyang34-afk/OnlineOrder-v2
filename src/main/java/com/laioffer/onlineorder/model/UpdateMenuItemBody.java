package com.laioffer.onlineorder.model;


import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;

import java.math.BigDecimal;


/** Admin change to a dish. Fields left null are not changed. */
public record UpdateMenuItemBody(
        @DecimalMin("0.00") @Digits(integer = 8, fraction = 2) BigDecimal price,
        @Min(0) Integer stock
) {
}
